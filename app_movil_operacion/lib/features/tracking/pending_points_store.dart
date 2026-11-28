import 'package:sqflite/sqflite.dart';

import '../../core/storage/local_database.dart';
import '../../core/util/json_utils.dart';
import 'tracking_models.dart';

class PointCounts {
  const PointCounts({this.pending = 0, this.synced = 0, this.rejected = 0});

  final int pending;
  final int synced;
  final int rejected;

  int get total => pending + synced + rejected;
}

/// Cola persistente de puntos GPS en SQLite. Los puntos NUNCA se borran al sincronizar: solo cambian
/// de estado, de modo que el historial local sobrevive a reinicios y a respuestas perdidas.
class PendingPointsStore {
  PendingPointsStore(this._local);

  final LocalDatabase _local;

  Database get _db => _local.db;

  /// Inserta un punto nuevo. Si el `clientPointId` ya existe no lo reemplaza (no se regenera ni
  /// se duplica un punto ya capturado).
  Future<void> add(LocalTrackingPoint p) =>
      _db.insert('tracking_points', p.toRow(), conflictAlgorithm: ConflictAlgorithm.ignore);

  Future<List<LocalTrackingPoint>> pending(String operationId, {int limit = 500}) async {
    final rows = await _db.query('tracking_points',
        where: 'operation_id = ? AND status = ?',
        whereArgs: [operationId, LocalPointStatus.pending],
        orderBy: 'captured_at ASC',
        limit: limit);
    return rows.map(LocalTrackingPoint.fromRow).toList();
  }

  Future<List<String>> operationsWithPending() async {
    final rows = await _db.rawQuery(
        'SELECT DISTINCT operation_id FROM tracking_points WHERE status = ?', [LocalPointStatus.pending]);
    return rows.map((r) => r['operation_id'] as String).toList();
  }

  Future<List<LocalTrackingPoint>> all(String operationId) async {
    final rows = await _db.query('tracking_points',
        where: 'operation_id = ?', whereArgs: [operationId], orderBy: 'captured_at DESC');
    return rows.map(LocalTrackingPoint.fromRow).toList();
  }

  Future<PointCounts> counts(String operationId) async {
    final rows = await _db.rawQuery(
        'SELECT status, COUNT(*) AS n FROM tracking_points WHERE operation_id = ? GROUP BY status', [operationId]);
    int n(String s) => (rows.where((r) => r['status'] == s).map((r) => r['n'] as int).firstOrNull) ?? 0;
    return PointCounts(
        pending: n(LocalPointStatus.pending), synced: n(LocalPointStatus.synced), rejected: n(LocalPointStatus.rejected));
  }

  Future<int> totalPending() async {
    final r = await _db.rawQuery('SELECT COUNT(*) AS n FROM tracking_points WHERE status = ?', [LocalPointStatus.pending]);
    return r.first['n'] as int;
  }

  /// ¿Ya hay un punto de esta operación con exactamente ese instante de captura? (misma lectura del
  /// GPS entregada dos veces por el sistema, p. ej. la última posición en caché).
  Future<bool> hasCaptureAt(String operationId, DateTime capturedAt) async {
    final r = await _db.rawQuery('SELECT 1 FROM tracking_points WHERE operation_id = ? AND captured_at = ? LIMIT 1',
        [operationId, toIsoUtc(capturedAt)]);
    return r.isNotEmpty;
  }

  Future<DateTime?> lastCapturedAt(String operationId) async {
    final r = await _db.rawQuery('SELECT MAX(captured_at) AS m FROM tracking_points WHERE operation_id = ?', [operationId]);
    final m = r.first['m'] as String?;
    return m == null ? null : DateTime.parse(m).toUtc();
  }

  Future<void> markSynced(Iterable<String> ids, DateTime at) => _batchUpdate(ids, {
        'status': LocalPointStatus.synced,
        'synced_at': toIsoUtc(at),
        'last_error': null,
      }, incrementAttempts: true);

  Future<void> markRejected(String id, String message) => _batchUpdate([id], {
        'status': LocalPointStatus.rejected,
        'last_error': message,
      }, incrementAttempts: true);

  /// El envío falló (red o error del servidor): el punto sigue PENDIENTE para reintentar.
  Future<void> markAttemptFailed(Iterable<String> ids, String error) =>
      _batchUpdate(ids, {'last_error': error}, incrementAttempts: true);

  Future<void> _batchUpdate(Iterable<String> ids, Map<String, Object?> values, {bool incrementAttempts = false}) async {
    final list = ids.toList();
    if (list.isEmpty) return;
    await _db.transaction((txn) async {
      for (final id in list) {
        await txn.update('tracking_points', values, where: 'client_point_id = ?', whereArgs: [id]);
        if (incrementAttempts) {
          await txn.rawUpdate('UPDATE tracking_points SET attempts = attempts + 1 WHERE client_point_id = ?', [id]);
        }
      }
    });
  }
}
