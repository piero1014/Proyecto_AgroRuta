import '../../core/api/api_exception.dart';
import '../../core/config/app_config.dart';
import 'pending_points_store.dart';
import 'tracking_api.dart';
import 'tracking_models.dart';

/// Resultado de una sincronización.
class SyncReport {
  SyncReport({
    this.sent = 0,
    this.accepted = 0,
    this.duplicates = 0,
    this.rejected = 0,
    this.remaining = 0,
    this.error,
    DateTime? at,
  }) : at = at ?? DateTime.now().toUtc();

  final int sent;
  final int accepted;
  final int duplicates;
  final int rejected;
  final int remaining;

  /// Error que detuvo la sincronización (red o API). Los puntos afectados siguen pendientes.
  final Object? error;
  final DateTime at;

  bool get offline => error is NetworkException;
  bool get ok => error == null;

  SyncReport operator +(SyncReport o) => SyncReport(
        sent: sent + o.sent,
        accepted: accepted + o.accepted,
        duplicates: duplicates + o.duplicates,
        rejected: rejected + o.rejected,
        remaining: o.remaining,
        error: o.error ?? error,
        at: o.at,
      );

  @override
  String toString() =>
      'SyncReport(sent=$sent accepted=$accepted duplicates=$duplicates rejected=$rejected remaining=$remaining error=$error)';
}

/// Envía la cola local al backend en lotes de hasta 500 puntos:
///
/// ```text
/// GPS -> SQLite (PENDING) -> conexión -> POST batch -> 200 BatchResult -> SYNCED / REJECTED
/// ```
///
/// - Un punto solo deja de estar PENDIENTE cuando el backend respondió 200.
/// - Aceptados y duplicados quedan SYNCED (el backend ya los tiene; no se generan de nuevo).
/// - Rechazados quedan REJECTED con el motivo (reenviarlos daría el mismo rechazo).
/// - Ante error de red, 5xx u otro error de API, los puntos siguen PENDIENTES y se reintenta luego
///   con el MISMO `clientPointId` (idempotente en el backend).
class TrackingSyncService {
  TrackingSyncService({required this.api, required this.store, DateTime Function()? clock})
      : _clock = clock ?? (() => DateTime.now().toUtc());

  final TrackingApi api;
  final PendingPointsStore store;
  final DateTime Function() _clock;

  Future<SyncReport>? _running;

  /// Sincroniza todas las operaciones con puntos pendientes. Llamadas concurrentes comparten la misma
  /// ejecución (no se envía dos veces el mismo lote en paralelo).
  Future<SyncReport> syncAll() {
    return _running ??= _syncAll().whenComplete(() => _running = null);
  }

  Future<SyncReport> _syncAll() async {
    var total = SyncReport();
    for (final op in await store.operationsWithPending()) {
      final r = await _syncOperation(op);
      total = total + r;
      if (r.offline) break; // sin red: no tiene sentido intentar las demás
    }
    total = total + SyncReport(remaining: await store.totalPending());
    return total;
  }

  Future<SyncReport> syncOperation(String operationId) async {
    if (_running != null) await _running;
    return _syncOperation(operationId);
  }

  Future<SyncReport> _syncOperation(String operationId) async {
    var report = SyncReport();
    var conflictRetried = false;
    while (true) {
      final batch = await store.pending(operationId, limit: AppConfig.maxBatchSize);
      if (batch.isEmpty) break;
      BatchResult result;
      try {
        result = await api.sendBatch(operationId, batch);
      } on NetworkException catch (e) {
        await store.markAttemptFailed(batch.map((p) => p.clientPointId), 'Sin conexión: ${e.cause}');
        report = report + SyncReport(error: e);
        break;
      } on ApiException catch (e) {
        await store.markAttemptFailed(batch.map((p) => p.clientPointId), '${e.code}: ${e.message}');
        // Reenvío simultáneo del mismo lote (ADR-030): reintentar una vez; los puntos ya guardados
        // volverán como duplicados.
        if (e.code == 'DATA_INTEGRITY_CONFLICT' && !conflictRetried) {
          conflictRetried = true;
          continue;
        }
        report = report + SyncReport(error: e);
        break;
      }
      final rejectedByIndex = {for (final r in result.rejected) r.index: r};
      final okIds = <String>[];
      for (var i = 0; i < batch.length; i++) {
        final rej = rejectedByIndex[i];
        if (rej == null) {
          okIds.add(batch[i].clientPointId);
        } else {
          await store.markRejected(batch[i].clientPointId, rej.toString());
        }
      }
      await store.markSynced(okIds, _clock());
      report = report +
          SyncReport(
              sent: batch.length, accepted: result.accepted, duplicates: result.duplicates, rejected: result.rejected.length);
    }
    return report + SyncReport(remaining: (await store.counts(operationId)).pending);
  }
}
