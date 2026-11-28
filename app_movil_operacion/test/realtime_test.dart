import 'dart:convert';

import 'package:agroruta_operacion/core/realtime/realtime_service.dart';
import 'package:agroruta_operacion/features/market/market_models.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

String _event(String id, String type, {Map<String, dynamic> payload = const {}}) => jsonEncode({
      'eventId': id,
      'eventType': type,
      'occurredAt': '2026-11-25T20:30:00Z',
      'entityId': 'n-1',
      'actorParticipantId': 'p-1',
      'payload': payload,
    });

/// Cliente STOMP simulado: no abre sockets; la prueba invoca los callbacks de [config].
class _FakeStompClient extends StompClient {
  _FakeStompClient(StompConfig config) : super(config: config);

  final subscribed = <String>[];
  bool deactivated = false;

  @override
  void activate() {}

  @override
  void deactivate() => deactivated = true;

  @override
  StompUnsubscribe subscribe({required String destination, required StompFrameCallback callback, Map<String, String>? headers}) {
    subscribed.add(destination);
    return ({Map<String, String>? unsubscribeHeaders}) {};
  }
}

void main() {
  group('RealtimeService (ADR-046)', () {
    test('URL del WebSocket a partir de la URL de la API', () {
      expect(RealtimeService.wsUrl('http://localhost:8081'), 'ws://localhost:8081/ws');
      expect(RealtimeService.wsUrl('https://api.agroruta.pe'), 'wss://api.agroruta.pe/ws');
    });

    test('parsea el sobre, descarta duplicados por eventId e ignora mensajes mal formados', () async {
      final rt = RealtimeService();
      final received = <RealtimeEvent>[];
      final sub = rt.events.listen(received.add);
      rt.handleFrameBody(_event('e1', 'negotiation.created', payload: {'unitPrice': 3.6, 'unit': 'KG', 'market': 'PRODUCT'}));
      rt.handleFrameBody(_event('e1', 'negotiation.created')); // duplicado (p. ej. reentrega)
      rt.handleFrameBody('{no es json');
      rt.handleFrameBody(null);
      rt.handleFrameBody(_event('e2', 'market.listing.created', payload: {'productType': 'BANANA', 'latitude': -12.17}));
      await Future<void>.delayed(Duration.zero);
      expect(received.map((e) => e.eventId), ['e1', 'e2']);
      expect(received.first.isNegotiation, isTrue);
      expect(received.first.numValue('unitPrice'), 3.6);
      expect(received.first.occurredAt, DateTime.utc(2026, 11, 25, 20, 30));
      expect(received.last.isMarket, isTrue);
      expect(received.last.numValue('latitude'), -12.17);
      await sub.cancel();
      rt.dispose();
    });

    test('reconexión: estados, re-suscripción, evento de resincronización y sin conexiones duplicadas', () async {
      final clients = <_FakeStompClient>[];
      final rt = RealtimeService(clientFactory: (c) {
        final f = _FakeStompClient(c);
        clients.add(f);
        return f;
      });
      final events = <RealtimeEvent>[];
      final sub = rt.events.listen(events.add);

      rt.start(token: 't1', marketTopics: const [MarketTopics.purchaseRequests]);
      expect(rt.state, RealtimeState.connecting);
      expect(clients.single.config.stompConnectHeaders, {'Authorization': 'Bearer t1'});
      clients.single.config.onConnect(StompFrame(command: 'CONNECTED'));
      expect(rt.state, RealtimeState.connected);
      expect(clients.single.subscribed, [MarketTopics.userQueue, MarketTopics.purchaseRequests]);

      // Misma sesión: no se abre una segunda conexión.
      rt.start(token: 't1', marketTopics: const [MarketTopics.purchaseRequests]);
      expect(clients.length, 1);

      // Se cae el socket → reconectando; vuelve → conectado, se re-suscribe y pide resincronizar por REST.
      clients.single.config.onWebSocketDone();
      expect(rt.state, RealtimeState.reconnecting);
      clients.single.config.onConnect(StompFrame(command: 'CONNECTED'));
      await Future<void>.delayed(Duration.zero);
      expect(rt.state, RealtimeState.connected);
      expect(clients.single.subscribed.length, 4);
      expect(events.single.isResync, isTrue);

      // Token rechazado por el servidor: se detiene sin reintentar.
      clients.single.config.onStompError(StompFrame(command: 'ERROR', body: 'UNAUTHENTICATED: token invalido o vencido'));
      expect(rt.state, RealtimeState.disconnected);
      expect(clients.single.deactivated, isTrue);

      // Otro rol/token → conexión nueva.
      rt.start(token: 't2', marketTopics: const [MarketTopics.offers]);
      expect(clients.length, 2);
      await sub.cancel();
      rt.dispose();
    });

    test('sin sesión el estado es desconectado', () {
      final rt = RealtimeService();
      expect(rt.state, RealtimeState.disconnected);
      rt.stop();
      expect(rt.isConnected, isFalse);
      rt.dispose();
    });
  });

  group('Mapa (ADR-047)', () {
    test('resumen con coordenadas y participante del mapa', () {
      final l = ProductListing.fromSummary({
        'id': 'a',
        'listingType': 'OFFER',
        'participantId': 'p',
        'actingCapability': 'PRODUCER',
        'productType': 'BANANA',
        'quantity': 500,
        'availableQuantity': 500,
        'unit': 'KG',
        'locationDescription': 'Lurín',
        'status': 'ACTIVE',
        'latitude': -12.27,
        'longitude': -76.87,
      });
      expect(l.hasCoordinates, isTrue);
      final noCoords = ProductListing.fromSummary({
        'id': 'b',
        'listingType': 'OFFER',
        'participantId': 'p',
        'productType': 'BANANA',
        'quantity': 1,
        'unit': 'KG',
        'status': 'ACTIVE',
      });
      expect(noCoords.hasCoordinates, isFalse);
      final m = MapParticipant.fromJson({
        'participantId': 'c',
        'displayName': 'Transportes Callao',
        'role': 'CARRIER',
        'locationDescription': 'Callao',
        'latitude': -12.052,
        'longitude': -77.118,
        'vehicleType': 'Camión pequeño',
        'vehicleCapacity': 1000,
        'vehicleCapacityUnit': 'KG',
        'activeListings': 2,
      });
      expect(m.activeListings, 2);
      expect(m.vehicleCapacity, 1000);
    });
  });
}
