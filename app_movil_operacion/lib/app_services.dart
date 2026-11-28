import 'dart:convert';

import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:flutter/foundation.dart';

import 'core/api/api_client.dart';
import 'core/config/app_config.dart';
import 'core/realtime/realtime_service.dart';
import 'core/storage/local_database.dart';
import 'features/auth/auth_api.dart';
import 'features/environment/environment_models.dart';
import 'features/lots/lot_models.dart';
import 'features/market/market_api.dart';
import 'features/participants/participant.dart';
import 'features/profile/profile_models.dart';
import 'features/tracking/location_source.dart';
import 'features/tracking/pending_points_store.dart';
import 'features/tracking/tracking_api.dart';
import 'features/tracking/tracking_controller.dart';
import 'features/tracking/tracking_sync_service.dart';
import 'features/transport/transport_api.dart';

/// Sesión de la cuenta autenticada (Sprint 5, ADR-042). Una cuenta OPERATOR representa exactamente un
/// participante; su `participantId` es el que se envía en cada operación y el backend lo verifica contra el token.
class Session extends ChangeNotifier {
  Session(this._local, this._participants, this._auth, [this._profiles]);

  final LocalDatabase _local;
  final ParticipantsApi _participants;
  final AuthApi _auth;
  final ProfileApi? _profiles;

  String? accessToken;
  DateTime? expiresAt;
  AuthUser? user;
  Participant? participant;

  /// Perfil privado propio (ADR-044). Nulo sin red o si aún no se cargó.
  Profile? profile;

  bool get isLoggedIn => accessToken != null && user != null;
  String? get participantId => user?.participantId;

  /// Rol de la app: el elegido al registrarse o, si no hay perfil, el inferido del tipo de participante.
  AppRole get role => profile?.role ?? AppRole.fromParticipantType(participant?.participantType);

  bool has(String capability) => participant?.has(capability) ?? false;

  /// Primera capacidad que tiene el participante en el orden de preferencia (la capacidad con la que actúa).
  String? firstCapability(List<String> preferred) {
    for (final c in preferred) {
      if (has(c)) return c;
    }
    return null;
  }

  /// Nombre a mostrar del propio participante.
  String get displayName => profile?.displayName ?? participant?.displayName ?? user?.participantDisplayName ?? '';

  Future<void> refreshProfile() async {
    if (_profiles == null || !isLoggedIn) return;
    try {
      profile = await _profiles.get();
    } catch (_) {
      // sin red: se conserva el anterior
    }
    notifyListeners();
  }

  void setProfile(Profile p) {
    profile = p;
    notifyListeners();
  }

  /// Registro (`POST /auth/register`): crea la cuenta y deja la sesión iniciada.
  Future<void> register(RegisterInput input) async {
    final r = await _auth.register(input.toJson());
    await _apply(r);
  }

  /// Restaura la sesión guardada. Sin red se conserva (el GPS sigue capturando y se sincroniza después);
  /// un 401 posterior la cierra.
  Future<void> load() async {
    accessToken = await _local.getSetting(SettingKeys.accessToken);
    expiresAt = DateTime.tryParse(await _local.getSetting(SettingKeys.accessTokenExpiresAt) ?? '');
    final raw = await _local.getSetting(SettingKeys.authUser);
    user = raw == null ? null : AuthUser.fromJson(jsonDecode(raw) as Map<String, dynamic>);
    if (accessToken != null && (user == null || (expiresAt != null && expiresAt!.isBefore(DateTime.now().toUtc())))) {
      await logout();
      return;
    }
    if (isLoggedIn) {
      await refreshParticipant();
      await refreshProfile();
    }
    notifyListeners();
  }

  Future<void> refreshParticipant() async {
    final pid = participantId;
    if (pid == null) return;
    try {
      participant = await _participants.get(pid);
    } catch (_) {
      participant = null; // sin red: se reintenta al refrescar
    }
  }

  /// Inicia sesión. Rechaza cuentas que no sean OPERATOR (administrador y regulador usan la web).
  Future<void> login(String username, String password) async {
    final r = await _auth.login(username, password);
    await _apply(r);
  }

  Future<void> _apply(LoginResult r) async {
    if (!r.user.isOperator) throw NotOperatorAccountException();
    accessToken = r.accessToken;
    expiresAt = r.expiresAt;
    user = r.user;
    await _local.setSetting(SettingKeys.accessToken, r.accessToken);
    await _local.setSetting(SettingKeys.accessTokenExpiresAt, r.expiresAt?.toIso8601String());
    await _local.setSetting(SettingKeys.authUser, jsonEncode(r.user.toJson()));
    await _local.setSetting(SettingKeys.participantId, r.user.participantId);
    await refreshParticipant();
    await refreshProfile();
    notifyListeners();
  }

  /// Cierra la sesión. No borra la cola GPS: los puntos pendientes se envían al volver a iniciar sesión.
  Future<void> logout() async {
    accessToken = null;
    expiresAt = null;
    user = null;
    participant = null;
    profile = null;
    await _local.setSetting(SettingKeys.accessToken, null);
    await _local.setSetting(SettingKeys.accessTokenExpiresAt, null);
    await _local.setSetting(SettingKeys.authUser, null);
    await _local.setSetting(SettingKeys.participantId, null);
    notifyListeners();
  }
}

/// Caché simple de nombres de participantes para mostrar transportista/contratante.
class ParticipantDirectory {
  ParticipantDirectory(this._api);

  final ParticipantsApi _api;
  final Map<String, Participant> _cache = {};

  Participant? cached(String id) => _cache[id];

  Future<Participant?> resolve(String id) async {
    if (_cache.containsKey(id)) return _cache[id];
    try {
      return _cache[id] = await _api.get(id);
    } catch (_) {
      return null;
    }
  }
}

/// Contenedor de dependencias de la app (sin paquetes de inyección adicionales).
class AppServices {
  AppServices._({
    required this.local,
    required this.api,
    required this.participants,
    required this.transport,
    required this.trackingApi,
    required this.environment,
    required this.session,
    required this.directory,
    required this.tracking,
    required this.lots,
    required this.profiles,
    required this.market,
    required this.realtime,
  });

  final LocalDatabase local;
  final ApiClient api;
  final ParticipantsApi participants;
  final TransportApi transport;
  final TrackingApi trackingApi;
  final EnvironmentApi environment;
  final Session session;
  final ParticipantDirectory directory;
  final TrackingController tracking;
  final LotApi lots;
  final ProfileApi profiles;
  final MarketApi market;

  /// Notificaciones STOMP (ADR-046). REST sigue siendo la fuente de verdad.
  final RealtimeService realtime;

  /// Temas del mercado que interesan a cada rol (no se envían todos los eventos a todos).
  static List<String> marketTopicsFor(AppRole role) => switch (role) {
        AppRole.producer => const [MarketTopics.purchaseRequests],
        AppRole.collector => const [MarketTopics.offers],
        AppRole.carrier => const [MarketTopics.transportRequests],
      };

  /// Conecta o desconecta el tiempo real según la sesión (una sola conexión por cuenta y rol).
  void _syncRealtime() {
    final token = session.accessToken;
    if (session.isLoggedIn && token != null) {
      realtime.start(token: token, marketTopics: marketTopicsFor(session.role));
    } else {
      realtime.stop();
    }
  }

  static late AppServices instance;

  static Future<AppServices> bootstrap() async {
    final local = await LocalDatabase.open();
    final savedUrl = await local.getSetting(SettingKeys.apiBaseUrl);
    if (savedUrl != null && AppConfig.isValidBaseUrl(savedUrl)) AppConfig.apiBaseUrl = savedUrl;

    final api = ApiClient();
    final participants = ParticipantsApi(api);
    final profiles = ProfileApi(api);
    final session = Session(local, participants, AuthApi(api), profiles);
    api.accessToken = () => session.accessToken;
    // Token vencido o cuenta deshabilitada: se cierra la sesión (la app vuelve al login; nada local se borra).
    api.onUnauthorized = () {
      if (session.isLoggedIn) session.logout();
    };
    final trackingApi = TrackingApi(api);
    final store = PendingPointsStore(local);
    final connectivity = Connectivity()
        .onConnectivityChanged
        .map((results) => results.any((r) => r != ConnectivityResult.none));
    final tracking = TrackingController(
      local: local,
      store: store,
      sync: TrackingSyncService(api: trackingApi, store: store),
      location: GeolocatorLocationSource(),
      connectivity: connectivity,
    );
    final s = AppServices._(
      local: local,
      api: api,
      participants: participants,
      transport: TransportApi(api),
      trackingApi: trackingApi,
      environment: EnvironmentApi(api),
      session: session,
      directory: ParticipantDirectory(participants),
      tracking: tracking,
      lots: LotApi(api),
      profiles: profiles,
      market: MarketApi(api),
      realtime: RealtimeService(),
    );
    instance = s;
    await s.session.load();
    session.addListener(s._syncRealtime);
    s._syncRealtime();
    await tracking.init();
    return s;
  }
}
