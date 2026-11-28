/// Integración REAL (Sprint 7): el cliente STOMP de la app contra el backend.
/// Acopiador publica necesidad → el productor la recibe en vivo; el productor oferta → el acopiador la recibe;
/// un tercero no recibe eventos privados; el mapa muestra solo a quien dio consentimiento.
/// Ejecutar (PowerShell): $env:AGRORUTA_BACKEND_URL = "http://localhost:8081"; flutter test test/integration
library;

import 'dart:async';
import 'dart:io';
import 'dart:math';

import 'package:agroruta_operacion/core/api/api_client.dart';
import 'package:agroruta_operacion/core/config/app_config.dart';
import 'package:agroruta_operacion/core/realtime/realtime_service.dart';
import 'package:agroruta_operacion/core/util/catalog.dart';
import 'package:agroruta_operacion/features/auth/auth_api.dart';
import 'package:agroruta_operacion/features/market/market_api.dart';
import 'package:agroruta_operacion/features/profile/profile_models.dart';
import 'package:flutter_test/flutter_test.dart';

final String? backendUrl = Platform.environment['AGRORUTA_BACKEND_URL'];

class _User {
  _User(this.token, this.participantId) : market = MarketApi(ApiClient(baseUrl: () => backendUrl!, accessToken: () => token));

  final String token;
  final String participantId;
  final MarketApi market;
}

Future<_User> _register(AppRole role, String email, ProfileFields f) async {
  final r = await AuthApi(ApiClient(baseUrl: () => backendUrl!)).register(
    RegisterInput(role: role, displayName: 'RT app ${role.code} (demo S7)', email: email, password: 'Clave-Demo-2026', fields: f).toJson(),
  );
  return _User(r.accessToken, r.user.participantId!);
}

Future<RealtimeEvent> _next(Stream<RealtimeEvent> s, String type, {Duration timeout = const Duration(seconds: 8)}) =>
    s.firstWhere((e) => e.eventType == type).timeout(timeout);

Future<void> _connected(RealtimeService rt) async {
  final until = DateTime.now().add(const Duration(seconds: 10));
  while (!rt.isConnected) {
    if (DateTime.now().isAfter(until)) throw TimeoutException('no conectó: ${rt.lastError}');
    await Future<void>.delayed(const Duration(milliseconds: 100));
  }
}

void main() {
  test('eventos en vivo con el cliente STOMP de la app y mapa con consentimiento', () async {
    AppConfig.apiBaseUrl = backendUrl!;
    final tag = Random.secure().nextInt(1 << 30).toRadixString(36);
    final today = DateTime.now().toUtc().subtract(const Duration(hours: 5));

    final producer = await _register(
      AppRole.producer,
      'rt.prod.$tag@demo.agroruta.pe',
      ProfileFields(
        documentType: 'DNI',
        documentNumber: '45678912',
        phone: '987654321',
        locationDescription: 'Lurín, Lima',
        latitude: -12.274561,
        longitude: -76.870123,
        operationZone: 'Lurín',
        mainProducts: ['BANANA'],
        showOnMap: true,
      ),
    );
    final collector = await _register(
      AppRole.collector,
      'rt.acop.$tag@demo.agroruta.pe',
      ProfileFields(documentType: 'RUC', documentNumber: '20123456789', phone: '987111222', locationDescription: 'Chorrillos', businessType: 'Centro de acopio', mainProducts: ['BANANA']),
    );
    final stranger = await _register(
      AppRole.carrier,
      'rt.trans.$tag@demo.agroruta.pe',
      ProfileFields(documentType: 'DNI', documentNumber: '11112222', phone: '987333444', locationDescription: 'Callao', operationZone: 'Callao', vehicleType: 'Camión', vehicleCapacity: 1000, vehicleCapacityUnit: 'KG'),
    );

    final rtProducer = RealtimeService()..start(token: producer.token, marketTopics: const [MarketTopics.purchaseRequests]);
    final rtCollector = RealtimeService()..start(token: collector.token, marketTopics: const [MarketTopics.offers]);
    final rtStranger = RealtimeService()..start(token: stranger.token, marketTopics: const [MarketTopics.transportRequests]);
    final strangerEvents = <RealtimeEvent>[];
    final strangerSub = rtStranger.events.listen(strangerEvents.add);
    try {
      await Future.wait([_connected(rtProducer), _connected(rtCollector), _connected(rtStranger)]);
      await Future<void>.delayed(const Duration(milliseconds: 500)); // suscripciones registradas

      // Token inválido: el servidor rechaza el CONNECT y el cliente no insiste.
      final rtBad = RealtimeService()..start(token: 'token-invalido', marketTopics: const []);
      await Future<void>.delayed(const Duration(seconds: 2));
      expect(rtBad.isConnected, isFalse);
      rtBad.dispose();

      // --- Nueva necesidad → el productor la recibe sin refrescar ---
      final created = _next(rtProducer.events, 'market.listing.created');
      final need = await collector.market.createPurchaseRequest({
        'buyerParticipantId': collector.participantId,
        'actingCapability': 'COLLECTOR',
        'productType': 'BANANA',
        'requestedQuantity': 80,
        'unit': 'KG',
        'deliveryLocation': {'description': 'Chorrillos, Lima', 'latitude': -12.17, 'longitude': -77.02},
        'requiredAt': toIsoDate(today.add(const Duration(days: 2))),
        'targetPrice': 3.5,
        'currency': 'PEN',
      });
      final e1 = await created;
      expect(e1.entityId, need.id);
      expect(e1.str('productType'), 'BANANA');
      expect(e1.numValue('latitude'), -12.17);

      // --- El productor oferta → el acopiador la recibe; luego contraoferta → el productor ---
      final toCollector = _next(rtCollector.events, 'negotiation.created');
      final n = await producer.market.openProductNegotiation(need.id, {
        'participantId': producer.participantId,
        'actingCapability': 'PRODUCER',
        'quantity': 80,
        'unit': 'KG',
        'unitPrice': 3.6,
        'currency': 'PEN',
      });
      final e2 = await toCollector;
      expect(e2.entityId, n.id);
      expect(e2.str('awaitingResponseFrom'), collector.participantId);
      expect(e2.numValue('unitPrice'), 3.6);

      final toProducer = _next(rtProducer.events, 'negotiation.counteroffered');
      await collector.market.counteroffer(n.id, {'participantId': collector.participantId, 'unitPrice': 3.4});
      expect((await toProducer).numValue('unitPrice'), 3.4);

      final accepted = _next(rtCollector.events, 'negotiation.accepted');
      await producer.market.accept(n.id, producer.participantId);
      expect((await accepted).str('commercialAgreementId'), isNotNull);

      // --- El tercero no recibió nada privado (ni del mercado de productos) ---
      await Future<void>.delayed(const Duration(seconds: 1));
      expect(strangerEvents.where((e) => e.isNegotiation), isEmpty);
      expect(strangerEvents.where((e) => e.entityId == need.id), isEmpty);

      // --- Mapa: el productor aparece (aceptó), el acopiador no; sin datos de contacto ---
      final map = await stranger.market.mapParticipants();
      final me = map.where((p) => p.participantId == producer.participantId).single;
      expect(me.latitude, -12.275);
      expect(me.mainProducts, ['BANANA']);
      expect(map.any((p) => p.participantId == collector.participantId), isFalse);
      // Tras aceptar los 80 kg la necesidad queda FULLY_COMMITTED: se busca sin filtro de estado.
      final needs = await stranger.market.searchProducts(listingType: 'PURCHASE_REQUEST', status: null, participantId: collector.participantId);
      expect(needs.content.firstWhere((l) => l.id == need.id).latitude, -12.17);
    } finally {
      await strangerSub.cancel();
      rtProducer.dispose();
      rtCollector.dispose();
      rtStranger.dispose();
    }
  }, skip: backendUrl == null ? 'Defina AGRORUTA_BACKEND_URL para ejecutar contra el backend real' : false, timeout: const Timeout(Duration(minutes: 2)));
}
