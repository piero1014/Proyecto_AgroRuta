import 'dart:async';

import 'package:flutter/foundation.dart';

import '../../core/config/app_config.dart';
import '../../core/storage/local_database.dart';
import '../../core/util/json_utils.dart';
import 'location_source.dart';
import 'pending_points_store.dart';
import 'tracking_models.dart';
import 'tracking_sync_service.dart';

/// Orquesta la captura GPS de UN transporte activo y la sincronización de la cola local.
///
/// - Frecuencia: `trackingIntervalMinutes` entregado por el backend (no una frecuencia fija).
/// - Android: la captura corre como servicio en primer plano (notificación persistente) mientras el
///   transporte esté en curso; sigue capturando con la pantalla apagada o la app en segundo plano.
/// - Cada lectura se guarda primero en SQLite y luego se intenta sincronizar.
/// - Se sincroniza al capturar, al recuperar conectividad, periódicamente si hay pendientes y a pedido.
class TrackingController extends ChangeNotifier {
  TrackingController({
    required this.local,
    required this.store,
    required this.sync,
    required this.location,
    Stream<bool>? connectivity,
    Duration? retryInterval,
  })  : _connectivity = connectivity,
        _retryInterval = retryInterval ?? AppConfig.syncRetryInterval;

  final LocalDatabase local;
  final PendingPointsStore store;
  final TrackingSyncService sync;
  final LocationSource location;
  final Stream<bool>? _connectivity;
  final Duration _retryInterval;

  StreamSubscription<LocationFix>? _positionSub;
  StreamSubscription<bool>? _connSub;
  Timer? _retryTimer;
  Timer? _intervalTimer;
  DateTime? _lastStoredAt;
  DateTime? _startedAt;
  bool _tickRunning = false;
  String? _deviceReference;

  String? activeOperationId;
  int intervalMinutes = AppConfig.defaultTrackingIntervalMinutes;
  LocationFix? lastFix;
  DateTime? lastAutoCaptureAt;
  SyncReport? lastSync;
  String? captureError;
  bool syncing = false;
  bool? online;
  int pendingTotal = 0;

  bool get capturing => _positionSub != null;

  bool isTracking(String operationId) => activeOperationId == operationId && capturing;

  Future<void> init() async {
    _deviceReference = await local.getSetting(SettingKeys.deviceReference);
    if (_deviceReference == null) {
      _deviceReference = 'android-${uuidV4().substring(0, 8)}';
      await local.setSetting(SettingKeys.deviceReference, _deviceReference);
    }
    _connSub = _connectivity?.listen((isOnline) {
      final wasOffline = online == false;
      online = isOnline;
      notifyListeners();
      if (isOnline && wasOffline) unawaited(syncNow()); // conexión recuperada -> batch
    });
    _retryTimer = Timer.periodic(_retryInterval, (_) async {
      if (pendingTotal > 0) await syncNow();
    });
    // Reanudar la sesión de rastreo si la app se cerró con un transporte en curso.
    final opId = await local.getSetting(SettingKeys.activeTrackingOperationId);
    final interval = int.tryParse(await local.getSetting(SettingKeys.activeTrackingIntervalMinutes) ?? '');
    final startedAt = DateTime.tryParse(await local.getSetting(SettingKeys.activeTrackingStartedAt) ?? '');
    await refreshPending();
    if (opId != null) {
      try {
        await _startWatching(opId, interval ?? AppConfig.defaultTrackingIntervalMinutes,
            startedAt: startedAt, captureImmediately: false);
      } on LocationPermissionException catch (e) {
        activeOperationId = opId;
        captureError = e.message;
        notifyListeners();
      }
    }
    unawaited(syncNow());
  }

  /// Inicia la captura para la operación. [trackingIntervalMinutes] y [startedAt] vienen del backend.
  Future<void> startTracking(String operationId, int trackingIntervalMinutes, {DateTime? startedAt}) async {
    await _startWatching(operationId, trackingIntervalMinutes, startedAt: startedAt, captureImmediately: true);
  }

  Future<void> _startWatching(String operationId, int minutes,
      {DateTime? startedAt, required bool captureImmediately}) async {
    await location.ensurePermission();
    await _positionSub?.cancel();
    _positionSub = null;
    activeOperationId = operationId;
    _startedAt = startedAt?.toUtc();
    intervalMinutes = minutes.clamp(AppConfig.minTrackingIntervalMinutes, AppConfig.maxTrackingIntervalMinutes);
    captureError = null;
    await local.setSetting(SettingKeys.activeTrackingOperationId, operationId);
    await local.setSetting(SettingKeys.activeTrackingIntervalMinutes, '$intervalMinutes');
    await local.setSetting(SettingKeys.activeTrackingStartedAt, _startedAt?.toIso8601String());
    _lastStoredAt = await store.lastCapturedAt(operationId);
    // Temporizador propio: el proveedor fused puede no entregar lecturas cuando el teléfono está
    // quieto (verificado en el teléfono). Cada minuto se comprueba si pasó el intervalo del backend
    // sin un punto y, si es así, se pide una lectura fresca. El servicio en primer plano (con wake
    // lock) mantiene vivo el proceso con la pantalla apagada.
    _intervalTimer?.cancel();
    _intervalTimer = Timer.periodic(_checkEvery, (_) => periodicTick());
    _positionSub = location.watch(Duration(minutes: intervalMinutes)).listen(
      (fix) => _onFix(fix, manual: false),
      onError: (Object e) {
        captureError = 'Error de ubicación: $e';
        notifyListeners();
      },
    );
    notifyListeners();
    if (captureImmediately) {
      await captureNow();
    }
  }

  static const Duration _checkEvery = Duration(minutes: 1);

  /// Si desde la última captura pasó el intervalo del backend, toma una lectura nueva.
  Future<void> periodicTick({DateTime? now}) async {
    if (activeOperationId == null || _tickRunning) return;
    final t = now ?? DateTime.now().toUtc();
    final last = _lastStoredAt;
    if (last != null && t.difference(last) < Duration(minutes: intervalMinutes)) return;
    _tickRunning = true;
    try {
      await _onFix(await location.current(), manual: false);
    } catch (e) {
      captureError = 'No se pudo obtener la ubicación periódica: $e';
      notifyListeners();
    } finally {
      _tickRunning = false;
    }
  }

  /// Lectura inmediata (botón "Capturar ahora" o primer punto al iniciar). Usa el GPS real.
  Future<void> captureNow() async {
    final opId = activeOperationId;
    if (opId == null) return;
    try {
      await location.ensurePermission();
      await _onFix(await location.current(), manual: true);
    } catch (e) {
      captureError = 'No se pudo obtener la ubicación: $e';
      notifyListeners();
    }
  }

  Future<void> _onFix(LocationFix fix, {required bool manual}) async {
    final opId = activeOperationId;
    if (opId == null) return;
    // Al suscribirse, el proveedor entrega primero la última posición conocida, que puede ser de
    // antes del inicio (p. ej. la última lectura del transporte anterior). No es una lectura de este
    // viaje: el backend la rechazaría por estar fuera del periodo (verificado en el teléfono).
    final startedAt = _startedAt;
    if (startedAt != null && fix.capturedAt.isBefore(startedAt)) {
      if (manual) {
        captureError = 'El GPS entregó una lectura anterior al inicio del transporte; se descartó.';
        notifyListeners();
      }
      return;
    }
    // Android puede entregar la misma lectura (misma hora de captura) a dos solicitudes seguidas;
    // no es una posición nueva, así que no se genera otro punto (verificado en el teléfono).
    if (await store.hasCaptureAt(opId, fix.capturedAt)) {
      if (manual) {
        captureError = 'El GPS aún no entregó una lectura nueva; se conserva la anterior.';
        notifyListeners();
      }
      return;
    }
    if (!manual) {
      // Defensa ante ráfagas del proveedor: respeta el intervalo del backend (tolerancia 50 %).
      final last = lastAutoCaptureAt;
      if (last != null && fix.capturedAt.difference(last) < Duration(seconds: intervalMinutes * 30)) return;
      lastAutoCaptureAt = fix.capturedAt;
    }
    lastFix = fix;
    if (_lastStoredAt == null || fix.capturedAt.isAfter(_lastStoredAt!)) _lastStoredAt = fix.capturedAt;
    captureError = null;
    await store.add(LocalTrackingPoint(
      clientPointId: uuidV4(),
      operationId: opId,
      latitude: fix.latitude,
      longitude: fix.longitude,
      capturedAt: fix.capturedAt,
      gpsAccuracyMeters: fix.accuracyMeters,
      speed: fix.speed,
      source: TrackingSource.deviceGps,
      deviceReference: _deviceReference,
    ));
    await refreshPending();
    unawaited(syncNow());
  }

  /// Detiene la captura (al registrar la llegada). Los puntos pendientes se conservan y se siguen
  /// sincronizando: el backend acepta puntos del viaje sincronizados tarde.
  Future<void> stopTracking() async {
    await _positionSub?.cancel();
    _positionSub = null;
    _intervalTimer?.cancel();
    _intervalTimer = null;
    _lastStoredAt = null;
    _startedAt = null;
    activeOperationId = null;
    lastAutoCaptureAt = null;
    await local.setSetting(SettingKeys.activeTrackingOperationId, null);
    await local.setSetting(SettingKeys.activeTrackingIntervalMinutes, null);
    await local.setSetting(SettingKeys.activeTrackingStartedAt, null);
    notifyListeners();
  }

  Future<SyncReport>? _inflight;

  /// Espera a que termine la sincronización en curso (si la hay).
  Future<void> drain() async {
    while (_inflight != null) {
      await _inflight;
    }
  }

  Future<SyncReport> syncNow() {
    final f = _inflight ??= _syncNow().whenComplete(() => _inflight = null);
    return f;
  }

  Future<SyncReport> _syncNow() async {
    syncing = true;
    notifyListeners();
    try {
      final r = await sync.syncAll();
      lastSync = r;
      if (r.offline) {
        online = false;
      } else if (r.sent > 0 || r.ok) {
        online = true;
      }
      return r;
    } finally {
      syncing = false;
      await refreshPending();
    }
  }

  Future<void> refreshPending() async {
    pendingTotal = await store.totalPending();
    notifyListeners();
  }

  @override
  void dispose() {
    _positionSub?.cancel();
    _intervalTimer?.cancel();
    _connSub?.cancel();
    _retryTimer?.cancel();
    super.dispose();
  }
}
