/// Integración REAL con el backend del Sprint 4 (Spring Boot + PostgreSQL), usando las mismas
/// clases de la app (ApiClient, TransportApi, TrackingApi, TrackingController, cola SQLite).
///
/// La posición la entrega una fuente simulada (no hay GPS en el PC); la captura GPS real se
/// verifica en el teléfono (ver README).
///
/// Ejecutar (PowerShell):
///   $env:AGRORUTA_BACKEND_URL = "http://localhost:8081"; flutter test test/integration
///   (Sprint 5) además AGRORUTA_ADMIN_USER y AGRORUTA_ADMIN_PASSWORD: cuenta ADMIN para crear las cuentas de prueba.
/// Sin la variable, la prueba se omite. Crea datos "(demo app S4)" en la BD: solo desarrollo.
// ignore_for_file: avoid_print
library;

import 'dart:async';
import 'dart:io';

import 'package:agroruta_operacion/core/api/api_client.dart';
import 'package:agroruta_operacion/core/api/api_exception.dart';
import 'package:agroruta_operacion/core/util/json_utils.dart';
import 'package:agroruta_operacion/features/environment/environment_models.dart';
import 'package:agroruta_operacion/features/tracking/location_source.dart';
import 'package:agroruta_operacion/features/tracking/pending_points_store.dart';
import 'package:agroruta_operacion/features/tracking/tracking_api.dart';
import 'package:agroruta_operacion/features/tracking/tracking_controller.dart';
import 'package:agroruta_operacion/features/tracking/tracking_models.dart';
import 'package:agroruta_operacion/features/tracking/tracking_sync_service.dart';
import 'package:agroruta_operacion/features/transport/transport_api.dart';
import 'package:agroruta_operacion/features/transport/transport_models.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/auth_harness.dart';
import '../support/test_db.dart';

final String? backendUrl = Platform.environment['AGRORUTA_BACKEND_URL'];

class ScriptedLocation implements LocationSource {
  LocationFix? next;
  final stream = StreamController<LocationFix>.broadcast();
  @override
  Future<void> ensurePermission() async {}
  @override
  Future<LocationFix> current() async => next!;
  @override
  Stream<LocationFix> watch(Duration interval) => stream.stream;
}

Future<void> expectApiError(Future<Object?> Function() f, String code, ErrorKind kind) async {
  try {
    await f();
  } on ApiException catch (e) {
    expect(e.code, code, reason: e.toString());
    expect(e.kind, kind);
    print('    rechazo esperado: ${e.statusCode} ${e.code} — ${e.message} ${e.details.join('; ')}');
    return;
  }
  fail('Se esperaba $code');
}

void main() {
  test('Sprint 4 de punta a punta contra el backend real', () async {
    var base = backendUrl!;
    // Sprint 5: cada petición lleva el token del participante que actúa (ver test/support/auth_harness.dart).
    final auth = await AuthHarness.connect(backendUrl!);
    final api = ApiClient(baseUrl: () => base, httpClient: auth);
    final transport = TransportApi(api);
    final trackingApi = TrackingApi(api);
    final envApi = EnvironmentApi(api);
    final today = DateTime.now().toUtc().subtract(const Duration(hours: 5)).toIso8601String().substring(0, 10);
    final tomorrow = DateTime.now().toUtc().add(const Duration(hours: 19)).toIso8601String().substring(0, 10);

    Future<Map<String, dynamic>> post(String path, Object body) async => await api.post(path, body) as Map<String, dynamic>;
    Future<String> participant(String name, String type) async =>
        (await post('/participants', {'displayName': name, 'participantType': type}))['id'] as String;
    Future<Map<String, dynamic>> lot(num kg) => post('/lots', {
          'productType': 'AVOCADO', 'variety': 'HASS', 'quantity': kg, 'unit': 'KG',
          'productionLocation': {'description': 'Huaral, Lima, Peru'},
          'producerName': 'Productores Huaral (demo app S4)', 'harvestDate': today,
        });

    // ---- Preparación (marketplace del Sprint 3, no es parte de la app) ----
    print('Preparación: acuerdo comercial y logístico');
    final producer = await participant('Productores Huaral (demo app S4)', 'PRODUCER');
    final buyer = await participant('Acopio Lima (demo app S4)', 'INTERMEDIARY');
    final carrier = await participant('Transportes Andinos (demo app S4)', 'CARRIER');
    final lotA = await lot(1000);
    final div = await post('/lots/${lotA['id']}/subdivisions', {
      'parts': [{'quantity': 600, 'unit': 'KG'}, {'quantity': 400, 'unit': 'KG'}],
    });
    final s1 = (div['subLots'] as List).first as Map<String, dynamic>;
    final lotB = await lot(300);
    final offer = await post('/offers', {
      'sellerParticipantId': producer, 'actingCapability': 'PRODUCER', 'productType': 'AVOCADO', 'quantity': 900, 'unit': 'KG',
      'priceMode': 'NEGOTIABLE', 'unitPrice': 5, 'currency': 'PEN',
      'items': [{'lotId': s1['id'], 'quantity': 600, 'unit': 'KG'}, {'lotId': lotB['id'], 'quantity': 300, 'unit': 'KG'}],
      'pickupLocation': {'description': 'Huaral, Lima'}, 'availableFrom': today,
    });
    final neg = await post('/product-listings/${offer['id']}/negotiations', {
      'participantId': buyer, 'actingCapability': 'BUYER', 'quantity': 900, 'unit': 'KG', 'unitPrice': 5, 'currency': 'PEN',
    });
    final commercial = (await post('/negotiations/${neg['id']}/accept', {'participantId': producer}))['commercialAgreement'] as Map<String, dynamic>;
    final treq = await post('/transport-requests', {
      'requesterParticipantId': buyer, 'actingCapability': 'BUYER', 'cargoDescription': 'Palta Hass 900 kg (demo app S4)',
      'quantity': 900, 'unit': 'KG', 'pickupLocation': {'description': 'Huaral, Lima'},
      'deliveryLocation': {'description': 'Mercado Mayorista de Lima'}, 'requiredDate': tomorrow,
      'refrigerationRequired': true, 'relatedCommercialAgreementId': commercial['id'],
    });
    final tneg = await post('/transport-listings/${treq['id']}/negotiations', {
      'participantId': carrier, 'actingCapability': 'CARRIER', 'quantity': 900, 'unit': 'KG', 'unitPrice': 800,
      'pricingBasis': 'FLAT', 'currency': 'PEN',
    });
    final logistics = (await post('/negotiations/${tneg['id']}/accept', {'participantId': buyer}))['logisticsAgreement'] as Map<String, dynamic>;
    final laId = logistics['id'] as String;

    // ---- A. Lista: el acuerdo aparece para el transportista ----
    print('A. Lista de servicios del transportista');
    final agreements = await transport.listLogisticsAgreements(participantId: carrier, status: 'ACTIVE');
    expect(agreements.content.map((a) => a.id), contains(laId));

    // ---- Crear operación con intervalo (lo que luego usa el GPS) ----
    var op = await transport.createOperation(laId, participantId: carrier, trackingIntervalMinutes: 10);
    print('   operación ${op.id} ${op.status}, intervalo ${op.trackingIntervalMinutes} min, lotes ${op.lots.map((l) => '${l.lotCode}=${l.quantity}')}');
    expect(op.status, TransportStatus.pending);
    expect(op.trackingIntervalMinutes, 10);
    expect(op.lots, hasLength(2));
    expect(op.allowedActions, ['ASSIGN', 'CANCEL']);
    await expectApiError(() => transport.createOperation(laId, participantId: carrier), 'TRANSPORT_OPERATION_ALREADY_EXISTS', ErrorKind.duplicate);
    final listed = await transport.listOperations(participantId: carrier);
    expect(listed.content.map((o) => o.id), contains(op.id));

    // ---- Estados inválidos ----
    print('Estados inválidos en PENDING');
    await expectApiError(() => transport.start(op.id, participantId: carrier), 'INVALID_TRANSPORT_TRANSITION', ErrorKind.invalidState);
    await expectApiError(() => transport.arrive(op.id, participantId: carrier), 'INVALID_TRANSPORT_TRANSITION', ErrorKind.invalidState);
    await expectApiError(() => transport.assign(op.id, participantId: buyer, vehicle: Vehicle(plate: 'ABC-123', vehicleType: 'TRUCK')),
        'NOT_TRANSPORT_CARRIER', ErrorKind.forbidden);
    expect((await transport.getOperation(op.id)).status, TransportStatus.pending, reason: 'el backend mantiene la consistencia');

    // ---- C/D. Asignar y preparar ----
    print('C/D. Asignación y preparación');
    await expectApiError(() => transport.assign(op.id, participantId: carrier, vehicle: Vehicle(plate: 'abc', vehicleType: 'TRUCK')),
        'VALIDATION_ERROR', ErrorKind.validation);
    op = await transport.assign(op.id, participantId: carrier, vehicle: Vehicle(plate: 'ABC-123', vehicleType: 'REFRIGERATED_TRUCK', description: 'Furgón 5 t'), driverName: 'Conductor (demo)');
    expect(op.status, TransportStatus.assigned);
    expect(op.vehicle!.plate, 'ABC-123');
    await expectApiError(
        () => transport.prepare(op.id, participantId: carrier, lots: [CargoLotInput(s1['id'] as String, 650, 'KG'), CargoLotInput(lotB['id'] as String, 200, 'KG')]),
        'INSUFFICIENT_AVAILABLE_QUANTITY', ErrorKind.insufficientQuantity);
    op = await transport.prepare(op.id, participantId: carrier);
    expect(op.status, TransportStatus.ready);
    expect(op.allowedActions, contains('START'));

    // ---- E. Inicio + GPS offline con la cola SQLite real ----
    print('E. Inicio y captura GPS sin conexión');
    op = await transport.start(op.id, participantId: carrier);
    expect(op.status, TransportStatus.inTransit);
    final started = op.startedAt!;
    final db = await openTestDatabase();
    final store = PendingPointsStore(db);
    final location = ScriptedLocation();
    final connectivity = StreamController<bool>.broadcast();
    final controller = TrackingController(
        local: db, store: store, sync: TrackingSyncService(api: trackingApi, store: store), location: location,
        connectivity: connectivity.stream, retryInterval: const Duration(hours: 1));
    await controller.init();

    base = 'http://127.0.0.1:9'; // sin conexión: puerto cerrado
    connectivity.add(false);
    final route = [(-11.48, -77.19, 1), (-11.95, -77.06, 3), (-11.40, -77.15, 2)]; // capturas fuera de orden
    location.next = LocationFix(latitude: -11.49, longitude: -77.20, capturedAt: started.add(const Duration(milliseconds: 500)), accuracyMeters: 9);
    await controller.startTracking(op.id, op.trackingIntervalMinutes, startedAt: started); // primer punto al iniciar
    for (final (la, lo, s) in route) {
      location.next = LocationFix(latitude: la, longitude: lo, capturedAt: started.add(Duration(seconds: s)), accuracyMeters: 10.0 + s, speed: 15);
      await controller.captureNow();
    }
    await controller.drain();
    var counts = await store.counts(op.id);
    print('   sin red: ${counts.pending} pendientes, ${counts.synced} sincronizados; último error: ${controller.lastSync?.error}');
    expect(counts.pending, 4);
    expect(controller.lastSync!.offline, isTrue);

    print('   conexión recuperada -> batch');
    base = backendUrl!;
    connectivity.add(true);
    await Future<void>.delayed(const Duration(milliseconds: 200));
    await controller.drain();
    counts = await store.counts(op.id);
    print('   tras reconectar: ${counts.pending} pendientes, ${counts.synced} sincronizados; ${controller.lastSync}');
    expect(counts.pending, 0);
    expect(counts.synced, 4);
    expect(controller.lastSync!.accepted, 4);

    // ---- Duplicados: reenviar un punto ya sincronizado con el mismo clientPointId ----
    print('Duplicado por clientPointId');
    final already = (await store.all(op.id)).first;
    final dup = await trackingApi.sendBatch(op.id, [already, already]);
    print('   reenvío: aceptados ${dup.accepted}, duplicados ${dup.duplicates}');
    expect(dup.accepted, 0);
    expect(dup.duplicates, 2);

    // ---- 6. Historial, filtro temporal y última ubicación por captura ----
    print('6. Historial, intervalo y última ubicación');
    final hist = await trackingApi.history(op.id);
    expect(hist.totalElements, 4, reason: 'sin duplicados en el backend');
    final times = hist.content.map((p) => p.capturedAt).toList();
    expect(times, [...times]..sort());
    final latest = await trackingApi.latest(op.id);
    expect(latest!.latitude, -11.95, reason: 'la última por capturedAt (s=3), aunque se capturó/envió antes que s=2');
    final ranged = await trackingApi.history(op.id, from: started.add(const Duration(milliseconds: 1500)), to: started.add(const Duration(milliseconds: 2500)));
    expect(ranged.content.map((p) => p.latitude), [-11.40]);
    print('   ${hist.totalElements} puntos ordenados; última=(${latest.latitude},${latest.longitude}) capturada ${latest.capturedAt} recibida ${latest.receivedAt}');

    // ---- 7. Observaciones ambientales (separadas del GPS) ----
    print('7. Observaciones ambientales');
    final sensor = ObservationInput(variable: EnvVariable.airTemperature, value: 6.5, scope: EnvScope.cargoCompartment,
        sourceType: EnvSource.physicalSensor, sensorReference: 'LOGGER-01', capturedAt: started.add(const Duration(seconds: 2)));
    final weatherInCargo = ObservationInput(variable: EnvVariable.airTemperature, value: 20, scope: EnvScope.cargoCompartment,
        sourceType: EnvSource.weatherEstimate, provider: 'X', capturedAt: started.add(const Duration(seconds: 2)));
    expect(weatherInCargo.validate().keys, contains('scope'), reason: 'la app lo bloquea antes de enviar');
    final envRes = await envApi.send(op.id, [sensor, weatherInCargo]);
    expect(envRes.accepted, 1);
    expect(envRes.rejected.single.field, 'scope');
    expect((await envApi.send(op.id, [sensor])).duplicates, 1);
    final obs = (await envApi.list(op.id)).content.single;
    expect(obs.interpretation, contains('No representa la temperatura interna del producto'));
    print('   ${obs.value} ${obs.unit} ${obs.scope} -> ${obs.interpretation}');

    // ---- F. Llegada (detiene la captura) y sincronización tardía ----
    print('F. Llegada');
    await controller.stopTracking();
    op = await transport.arrive(op.id, participantId: carrier);
    expect(op.status, TransportStatus.arrived);
    final late = LocalTrackingPoint(clientPointId: uuidV4(), operationId: op.id, latitude: -12.0, longitude: -77.0, capturedAt: started.add(op.arrivedAt!.difference(started) ~/ 2), gpsAccuracyMeters: 7);
    final after = LocalTrackingPoint(clientPointId: uuidV4(), operationId: op.id, latitude: -12.0, longitude: -77.0, capturedAt: op.arrivedAt!.add(const Duration(seconds: 30)), gpsAccuracyMeters: 7);
    await store.add(late);
    await store.add(after);
    final lateSync = await controller.syncNow();
    print('   sincronización tardía: $lateSync');
    expect(lateSync.accepted, 1, reason: 'punto del viaje sincronizado después de la llegada');
    expect(lateSync.rejected, 1, reason: 'punto capturado después de la llegada');
    expect((await store.counts(op.id)).rejected, 1);

    // ---- G. Entrega: exceso, receptor no autorizado y entrega parcial ----
    print('G. Entrega');
    final s1Id = s1['id'] as String, bId = lotB['id'] as String;
    await expectApiError(
        () => transport.confirmDelivery(op.id, receiverParticipantId: buyer, actingCapability: 'BUYER', receptionStatus: 'PARTIAL',
            lots: [DeliveredLotInput(s1Id, 650), DeliveredLotInput(bId, 300)], observations: 'exceso'),
        'VALIDATION_ERROR', ErrorKind.validation);
    await expectApiError(
        () => transport.confirmDelivery(op.id, receiverParticipantId: carrier, actingCapability: 'CARRIER', receptionStatus: 'ACCEPTED',
            lots: [DeliveredLotInput(s1Id, 600), DeliveredLotInput(bId, 300)]),
        'NOT_AUTHORIZED_RECEIVER', ErrorKind.forbidden);
    await expectApiError(
        () => transport.confirmDelivery(op.id, receiverParticipantId: buyer, actingCapability: 'BUYER', receptionStatus: 'ACCEPTED',
            lots: [DeliveredLotInput(s1Id, 580), DeliveredLotInput(bId, 300)]),
        'VALIDATION_ERROR', ErrorKind.validation);
    expect((await transport.getOperation(op.id)).status, TransportStatus.arrived, reason: 'los rechazos no cambian el estado');
    final delivery = await transport.confirmDelivery(op.id, receiverParticipantId: buyer, actingCapability: 'BUYER', receptionStatus: 'PARTIAL',
        lots: [DeliveredLotInput(s1Id, 580), DeliveredLotInput(bId, 300)], observations: '20 kg con daño mecánico (demo)');
    expect(delivery.receptionStatus, 'PARTIAL');
    final dl1 = delivery.lots.firstWhere((l) => l.lotId == s1Id);
    expect([dl1.transportedQuantity, dl1.deliveredQuantity, dl1.rejectedQuantity], [600, 580, 20]);
    print('   ${delivery.receptionStatus}: ${delivery.lots.map((l) => '${l.lotCode} ${l.deliveredQuantity}/${l.transportedQuantity}')}');
    expect((await transport.getDelivery(op.id)).id, delivery.id);

    // ---- H. Finalizar y estado terminal ----
    print('H. Finalización');
    op = await transport.getOperation(op.id);
    expect(op.status, TransportStatus.delivered);
    expect(op.allowedActions, ['COMPLETE']);
    op = await transport.complete(op.id, participantId: carrier);
    expect(op.status, TransportStatus.completed);
    expect(op.allowedActions, isEmpty);
    await expectApiError(() => transport.start(op.id, participantId: carrier), 'INVALID_TRANSPORT_TRANSITION', ErrorKind.invalidState);
    await expectApiError(() => transport.cancel(op.id, participantId: carrier), 'INVALID_TRANSPORT_TRANSITION', ErrorKind.invalidState);

    // ---- Trazabilidad generada ----
    print('Trazabilidad del sublote ${s1['code']}');
    final events = (await api.get('/lots/$s1Id/events') as List).cast<Map<String, dynamic>>();
    final transportEvents = events.where((e) => e['relatedOperationId'] == op.id).map((e) => e['eventType']).toList();
    print('   eventos del transporte: $transportEvents');
    expect(transportEvents, ['DISPATCHED', 'MOVED', 'DELIVERED', 'DELIVERY_REJECTED']);
    final token = (s1['publicTraceabilityUrl'] as String).split('/').last;
    final pub = (await api.get('/public/traceability/$token')).toString();
    expect(pub.contains('ABC-123') || pub.contains('-11.95') || pub.contains('LOGGER-01') || pub.contains('DELIVERY_REJECTED'), isFalse,
        reason: 'la ficha pública no expone placa, GPS, sensor ni el rechazo privado');

    controller.dispose();
    await connectivity.close();
    await db.close();
    api.close();
    print('OK — operación ${op.id}');
  }, skip: backendUrl == null ? 'Definir AGRORUTA_BACKEND_URL para ejecutar contra el backend real' : false, timeout: const Timeout(Duration(minutes: 3)));
}
