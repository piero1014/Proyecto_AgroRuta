import 'dart:async';
import 'dart:collection';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../config/app_config.dart';

/// Estado de la conexión en tiempo real (la app funciona igual por REST en cualquiera de ellos).
enum RealtimeState { disconnected, connecting, connected, reconnecting }

/// Sobre de evento (contracts/realtime-events.md, ADR-046).
class RealtimeEvent {
  RealtimeEvent({
    required this.eventId,
    required this.eventType,
    this.occurredAt,
    this.entityId,
    this.actorParticipantId,
    this.payload = const {},
  });

  /// Evento sintético local tras reconectar: las pantallas deben recargar lo que pudo cambiar sin conexión.
  static const resyncType = 'client.resync';

  final String eventId;
  final String eventType;
  final DateTime? occurredAt;
  final String? entityId;
  final String? actorParticipantId;
  final Map<String, dynamic> payload;

  bool get isNegotiation => eventType.startsWith('negotiation.');
  bool get isMarket => eventType.startsWith('market.');
  bool get isTransport => eventType.startsWith('transport.');
  bool get isResync => eventType == resyncType;

  String? str(String key) => payload[key]?.toString();
  double? numValue(String key) => (payload[key] as num?)?.toDouble();

  factory RealtimeEvent.fromJson(Map<String, dynamic> j) => RealtimeEvent(
        eventId: j['eventId'] as String,
        eventType: j['eventType'] as String,
        occurredAt: DateTime.tryParse(j['occurredAt'] as String? ?? ''),
        entityId: j['entityId'] as String?,
        actorParticipantId: j['actorParticipantId'] as String?,
        payload: (j['payload'] as Map?)?.cast<String, dynamic>() ?? const {},
      );
}

/// Temas del mercado según el rol (contracts/realtime-events.md).
abstract final class MarketTopics {
  static const offers = '/topic/market/offers';
  static const purchaseRequests = '/topic/market/purchase-requests';
  static const transportRequests = '/topic/market/transport-requests';
  static const transportOffers = '/topic/market/transport-offers';
  static const userQueue = '/user/queue/events';
}

/// Cliente STOMP único de la app. REST persiste; aquí solo llegan avisos de que algo ocurrió.
/// - Una sola conexión: [start] con el mismo token y temas no reconecta (evita conexiones duplicadas).
/// - Reconexión automática cada 5 s; al volver emite [RealtimeEvent.resyncType] para recuperar el estado por REST.
/// - Eventos sin duplicados por `eventId`.
class RealtimeService extends ChangeNotifier {
  RealtimeService({StompClient Function(StompConfig config)? clientFactory})
      : _factory = clientFactory ?? ((c) => StompClient(config: c));

  final StompClient Function(StompConfig config) _factory;
  final _events = StreamController<RealtimeEvent>.broadcast();
  final _seen = Queue<String>();
  final _seenSet = <String>{};

  StompClient? _client;
  String? _token;
  List<String> _topics = const [];
  bool _everConnected = false;
  RealtimeState _state = RealtimeState.disconnected;
  String? lastError;

  RealtimeState get state => _state;
  bool get isConnected => _state == RealtimeState.connected;
  Stream<RealtimeEvent> get events => _events.stream;

  /// `http://host:8081` → `ws://host:8081/ws` (https → wss).
  static String wsUrl(String apiBaseUrl) {
    final u = Uri.parse(apiBaseUrl);
    return u.replace(scheme: u.scheme == 'https' ? 'wss' : 'ws', path: '/ws').toString();
  }

  void _set(RealtimeState s) {
    if (_state == s) return;
    _state = s;
    notifyListeners();
  }

  /// Conecta (o reconecta si cambió el token o los temas).
  void start({required String token, required List<String> marketTopics}) {
    final topics = [MarketTopics.userQueue, ...marketTopics];
    if (_client != null && _token == token && listEquals(_topics, topics)) return;
    stop();
    _token = token;
    _topics = topics;
    _everConnected = false;
    _set(RealtimeState.connecting);
    final client = _factory(StompConfig(
      url: wsUrl(AppConfig.apiBaseUrl),
      stompConnectHeaders: {'Authorization': 'Bearer $token'},
      reconnectDelay: const Duration(seconds: 5),
      heartbeatIncoming: const Duration(seconds: 20),
      heartbeatOutgoing: const Duration(seconds: 20),
      connectionTimeout: const Duration(seconds: 10),
      onConnect: (_) => _onConnect(),
      onStompError: (frame) => _onError(frame.body ?? frame.headers['message'] ?? 'STOMP ERROR'),
      onWebSocketError: (e) => _onError(e.toString()),
      onWebSocketDone: _onDone,
      onDisconnect: (_) => _onDone(),
    ));
    _client = client;
    client.activate();
  }

  void _onConnect() {
    final client = _client;
    if (client == null) return;
    for (final t in _topics) {
      client.subscribe(destination: t, callback: (frame) => handleFrameBody(frame.body));
    }
    final wasReconnect = _everConnected;
    _everConnected = true;
    lastError = null;
    _set(RealtimeState.connected);
    if (wasReconnect) {
      _events.add(RealtimeEvent(eventId: 'resync-${DateTime.now().microsecondsSinceEpoch}', eventType: RealtimeEvent.resyncType));
    }
  }

  void _onError(String message) {
    lastError = message;
    if (message.contains('UNAUTHENTICATED') || message.contains('FORBIDDEN_ROLE')) {
      // Token vencido o cuenta deshabilitada: no insistir. El 401 de REST cerrará la sesión.
      stop();
      return;
    }
    if (_client != null) _set(RealtimeState.reconnecting);
  }

  void _onDone() {
    if (_client != null && _state != RealtimeState.disconnected) _set(RealtimeState.reconnecting);
  }

  /// Procesa el cuerpo JSON de un frame MESSAGE. Visible para pruebas.
  @visibleForTesting
  void handleFrameBody(String? body) {
    if (body == null || body.isEmpty) return;
    RealtimeEvent e;
    try {
      e = RealtimeEvent.fromJson(jsonDecode(body) as Map<String, dynamic>);
    } catch (_) {
      return; // un mensaje mal formado no rompe la app
    }
    if (!_seenSet.add(e.eventId)) return;
    _seen.add(e.eventId);
    if (_seen.length > 300) _seenSet.remove(_seen.removeFirst());
    _events.add(e);
  }

  void stop() {
    final c = _client;
    _client = null;
    _token = null;
    _topics = const [];
    c?.deactivate();
    _set(RealtimeState.disconnected);
  }

  @override
  void dispose() {
    stop();
    _events.close();
    super.dispose();
  }
}
