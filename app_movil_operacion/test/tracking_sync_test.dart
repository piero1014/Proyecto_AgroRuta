import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:agroruta_operacion/core/api/api_client.dart';
import 'package:agroruta_operacion/core/storage/local_database.dart';
import 'package:agroruta_operacion/features/tracking/location_source.dart';
import 'package:agroruta_operacion/features/tracking/pending_points_store.dart';
import 'package:agroruta_operacion/features/tracking/tracking_api.dart';
import 'package:agroruta_operacion/features/tracking/tracking_controller.dart';
import 'package:agroruta_operacion/features/tracking/tracking_models.dart';
import 'package:agroruta_operacion/features/tracking/tracking_sync_service.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'support/test_db.dart';

/// Backend simulado con la semántica de BatchResult (§6.2): idempotente por clientPointId.
class FakeTrackingBackend {
  final Set<String> stored = {};
  final List<List<Map<String, dynamic>>> batches = [];
  bool offline = false;
  bool Function(Map<String, dynamic> point)? rejectIf;

  late final MockClient client = MockClient((req) async {
    if (offline) throw const SocketException('Network is unreachable');
    final points = (jsonDecode(req.body)['points'] as List).cast<Map<String, dynamic>>();
    batches.add(points);
    var accepted = 0, duplicates = 0;
    final rejected = <Map<String, dynamic>>[];
    for (var i = 0; i < points.length; i++) {
      final p = points[i];
      if (rejectIf?.call(p) ?? false) {
        rejected.add({'index': i, 'clientId': p['clientPointId'], 'field': 'capturedAt', 'message': 'fuera de la ventana del viaje'});
      } else if (stored.add(p['clientPointId'] as String)) {
        accepted++;
      } else {
        duplicates++;
      }
    }
    return http.Response(
        jsonEncode({'received': points.length, 'accepted': accepted, 'duplicates': duplicates, 'rejected': rejected}), 200,
        headers: {'content-type': 'application/json'});
  });
}

class FakeLocationSource implements LocationSource {
  final controller = StreamController<LocationFix>.broadcast();
  Duration? requestedInterval;
  LocationFix next = LocationFix(latitude: -11.49, longitude: -77.2, capturedAt: DateTime.now().toUtc(), accuracyMeters: 8);

  @override
  Future<void> ensurePermission() async {}

  @override
  Future<LocationFix> current() async => next;

  @override
  Stream<LocationFix> watch(Duration interval) {
    requestedInterval = interval;
    return controller.stream;
  }
}

LocalTrackingPoint point(String op, int minute, {String? id}) => LocalTrackingPoint(
      clientPointId: id ?? 'p-$minute-${DateTime.now().microsecondsSinceEpoch}',
      operationId: op,
      latitude: -11.4 - minute / 1000,
      longitude: -77.1,
      capturedAt: DateTime.utc(2026, 11, 7, 12, minute),
      gpsAccuracyMeters: 10,
    );

void main() {
  late LocalDatabase db;
  late PendingPointsStore store;
  late FakeTrackingBackend backend;
  late TrackingSyncService sync;

  setUp(() async {
    db = await openTestDatabase();
    store = PendingPointsStore(db);
    backend = FakeTrackingBackend();
    sync = TrackingSyncService(
        api: TrackingApi(ApiClient(httpClient: backend.client, baseUrl: () => 'http://backend.test')), store: store);
  });

  tearDown(() => db.close());

  test('sin conexión los puntos quedan pendientes y no se borran; al volver la red se envían en lote', () async {
    backend.offline = true;
    for (var m = 0; m < 3; m++) {
      await store.add(point('op1', m));
    }
    final r1 = await sync.syncAll();
    expect(r1.offline, isTrue);
    expect((await store.counts('op1')).pending, 3);
    expect((await store.all('op1')).every((p) => p.attempts == 1 && p.lastError!.contains('Sin conexión')), isTrue);

    backend.offline = false;
    final r2 = await sync.syncAll();
    expect(r2.ok, isTrue);
    expect(r2.sent, 3);
    expect(r2.accepted, 3);
    expect(backend.batches, hasLength(1)); // un único batch
    final c = await store.counts('op1');
    expect(c.pending, 0);
    expect(c.synced, 3);
    expect(c.total, 3); // conservados localmente
  });

  test('respuesta perdida: el reenvío usa el mismo clientPointId y el backend lo cuenta como duplicado', () async {
    await store.add(point('op1', 1, id: 'fixed-id-1'));
    // El backend ya lo guardó (p. ej. se perdió la respuesta anterior).
    backend.stored.add('fixed-id-1');
    final r = await sync.syncAll();
    expect(r.duplicates, 1);
    expect(r.accepted, 0);
    expect(backend.batches.single.single['clientPointId'], 'fixed-id-1');
    expect((await store.counts('op1')).synced, 1);
    // Un segundo ciclo no reenvía nada: el punto ya no está pendiente.
    await sync.syncAll();
    expect(backend.batches, hasLength(1));
  });

  test('insertar dos veces el mismo clientPointId no lo duplica localmente', () async {
    await store.add(point('op1', 1, id: 'same'));
    await store.add(point('op1', 2, id: 'same'));
    expect((await store.counts('op1')).total, 1);
  });

  test('los rechazados quedan REJECTED con el motivo y no se reintentan', () async {
    backend.rejectIf = (p) => (p['capturedAt'] as String).contains('12:02');
    for (var m = 1; m <= 3; m++) {
      await store.add(point('op1', m));
    }
    final r = await sync.syncAll();
    expect(r.accepted, 2);
    expect(r.rejected, 1);
    final rejected = (await store.all('op1')).where((p) => p.status == LocalPointStatus.rejected).single;
    expect(rejected.lastError, contains('capturedAt'));
    await sync.syncAll();
    expect(backend.batches, hasLength(1));
  });

  test('más de 500 pendientes se envían en varios lotes de máximo 500', () async {
    for (var i = 0; i < 520; i++) {
      await store.add(LocalTrackingPoint(
          clientPointId: 'bulk-$i', operationId: 'op1', latitude: -11, longitude: -77, capturedAt: DateTime.utc(2026, 11, 7, 12).add(Duration(seconds: i)), gpsAccuracyMeters: 5));
    }
    final r = await sync.syncAll();
    expect(backend.batches.map((b) => b.length), [500, 20]);
    expect(r.accepted, 520);
  });

  test('el JSON del punto respeta el contrato y no incluye temperatura ni humedad', () {
    final json = point('op1', 5, id: 'x').toApiJson();
    expect(json.keys.toSet(), {'clientPointId', 'latitude', 'longitude', 'capturedAt', 'gpsAccuracyMeters', 'source'});
    expect(json['source'], 'DEVICE_GPS');
    expect(json['capturedAt'], '2026-11-07T12:05:00.000Z');
  });

  group('TrackingController', () {
    late FakeLocationSource location;
    late StreamController<bool> connectivity;
    late TrackingController controller;

    setUp(() async {
      location = FakeLocationSource();
      connectivity = StreamController<bool>.broadcast();
      controller = TrackingController(
          local: db, store: store, sync: sync, location: location, connectivity: connectivity.stream, retryInterval: const Duration(hours: 1));
      await controller.init();
    });

    tearDown(() async {
      await Future<void>.delayed(const Duration(milliseconds: 100));
      await controller.drain();
      controller.dispose();
      await connectivity.close();
    });

    test('usa trackingIntervalMinutes del backend y captura un primer punto al iniciar', () async {
      await controller.startTracking('op2', 15);
      expect(location.requestedInterval, const Duration(minutes: 15));
      expect(controller.isTracking('op2'), isTrue);
      expect((await store.counts('op2')).total, 1);
      expect(await db.getSetting(SettingKeys.activeTrackingOperationId), 'op2');
    });

    test('ignora ráfagas más rápidas que el intervalo y acepta las lecturas periódicas', () async {
      await controller.startTracking('op2', 10);
      final t0 = DateTime.utc(2026, 11, 7, 13);
      location.controller.add(LocationFix(latitude: -11.5, longitude: -77.2, capturedAt: t0, accuracyMeters: 5));
      location.controller.add(LocationFix(latitude: -11.5, longitude: -77.2, capturedAt: t0.add(const Duration(minutes: 1)), accuracyMeters: 5));
      location.controller.add(LocationFix(latitude: -11.6, longitude: -77.2, capturedAt: t0.add(const Duration(minutes: 10)), accuracyMeters: 5));
      await Future<void>.delayed(const Duration(milliseconds: 300));
      expect((await store.counts('op2')).total, 3); // inicial + 2 periódicas (la ráfaga se descarta)
    });

    test('captura offline y sincroniza al recuperar la conexión', () async {
      backend.offline = true;
      connectivity.add(false);
      await controller.startTracking('op3', 10);
      location.controller.add(LocationFix(latitude: -11.7, longitude: -77.1, capturedAt: DateTime.now().toUtc().add(const Duration(minutes: 10)), accuracyMeters: 9));
      await Future<void>.delayed(const Duration(milliseconds: 300));
      expect((await store.counts('op3')).pending, 2);
      expect(controller.pendingTotal, 2);

      backend.offline = false;
      connectivity.add(true); // conexión recuperada
      await Future<void>.delayed(const Duration(milliseconds: 500));
      final c = await store.counts('op3');
      expect(c.pending, 0);
      expect(c.synced, 2);
      expect(backend.stored, hasLength(2));
    });

    test('la misma lectura entregada dos veces (mismo capturedAt) no genera un segundo punto', () async {
      await controller.startTracking('op5', 10); // captura location.next
      await controller.captureNow(); // el sistema devuelve la misma lectura
      location.controller.add(location.next); // y el stream también
      await Future<void>.delayed(const Duration(milliseconds: 300));
      expect((await store.counts('op5')).total, 1);
    });

    test('descarta la última posición conocida anterior al inicio del transporte (startedAt del backend)', () async {
      final started = DateTime.utc(2026, 11, 9, 7, 39, 7);
      // Lectura en caché del transporte anterior, 7 minutos antes del inicio.
      final stale = LocationFix(latitude: -11.97, longitude: -77.08, capturedAt: started.subtract(const Duration(minutes: 7)), accuracyMeters: 10);
      location.next = stale;
      await controller.startTracking('op7', 10, startedAt: started);
      location.controller.add(stale); // el stream la emite al suscribirse
      await Future<void>.delayed(const Duration(milliseconds: 300));
      expect((await store.counts('op7')).total, 0);
      expect(controller.captureError, contains('anterior al inicio'));
      expect(await db.getSetting(SettingKeys.activeTrackingStartedAt), started.toIso8601String());
      // Una lectura posterior al inicio sí se guarda.
      location.controller.add(LocationFix(latitude: -11.98, longitude: -77.08, capturedAt: started.add(const Duration(seconds: 2)), accuracyMeters: 9));
      await Future<void>.delayed(const Duration(milliseconds: 300));
      expect((await store.counts('op7')).total, 1);
      await controller.stopTracking();
      expect(await db.getSetting(SettingKeys.activeTrackingStartedAt), isNull);
    });

    test('si el proveedor no entrega lecturas, el temporizador captura al cumplirse el intervalo', () async {
      final t0 = DateTime.now().toUtc();
      location.next = LocationFix(latitude: -11.1, longitude: -77.1, capturedAt: t0, accuracyMeters: 5);
      await controller.startTracking('op6', 10);
      expect((await store.counts('op6')).total, 1);
      // 9 minutos sin lecturas del stream: todavía no corresponde.
      location.next = LocationFix(latitude: -11.2, longitude: -77.1, capturedAt: t0.add(const Duration(minutes: 9)), accuracyMeters: 5);
      await controller.periodicTick(now: t0.add(const Duration(minutes: 9)));
      expect((await store.counts('op6')).total, 1);
      // A los 10 minutos se toma una lectura nueva.
      location.next = LocationFix(latitude: -11.3, longitude: -77.1, capturedAt: t0.add(const Duration(minutes: 10)), accuracyMeters: 5);
      await controller.periodicTick(now: t0.add(const Duration(minutes: 10)));
      expect((await store.counts('op6')).total, 2);
    });

    test('stopTracking detiene la captura y limpia la sesión persistida', () async {
      await controller.startTracking('op4', 10);
      await controller.stopTracking();
      expect(controller.capturing, isFalse);
      expect(await db.getSetting(SettingKeys.activeTrackingOperationId), isNull);
    });
  });
}
