import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/util/json_utils.dart';
import '../transport/transport_models.dart';
import 'tracking_models.dart';

/// Endpoints GPS (contracts §6.2). Solo REST; no se usa WebSocket.
class TrackingApi {
  TrackingApi(this._api);

  final ApiClient _api;

  /// `POST /transport-operations/{id}/tracking-points` con 1..500 puntos.
  Future<BatchResult> sendBatch(String operationId, List<LocalTrackingPoint> points) async {
    final body = await _api.post('/transport-operations/$operationId/tracking-points', {
      'points': points.map((p) => p.toApiJson()).toList(),
    });
    return BatchResult.fromJson(body as Map<String, dynamic>);
  }

  /// `GET .../tracking-points?from=&to=&page=&size=` ordenado por `capturedAt` (size ≤ 100).
  Future<PageResult<TrackingPoint>> history(String operationId, {DateTime? from, DateTime? to, int page = 0, int size = 100}) async {
    final body = await _api.get('/transport-operations/$operationId/tracking-points', query: {
      'from': from == null ? null : toIsoUtc(from),
      'to': to == null ? null : toIsoUtc(to),
      'page': page,
      'size': size,
    });
    return PageResult.fromJson(body as Map<String, dynamic>, TrackingPoint.fromJson);
  }

  /// `GET .../tracking-points/latest`: última posición por instante de CAPTURA (criterio del backend).
  /// Devuelve `null` cuando el backend responde `404 TRACKING_POINT_NOT_FOUND`.
  Future<TrackingPoint?> latest(String operationId) async {
    try {
      return TrackingPoint.fromJson(await _api.get('/transport-operations/$operationId/tracking-points/latest') as Map<String, dynamic>);
    } on ApiException catch (e) {
      if (e.code == 'TRACKING_POINT_NOT_FOUND') return null;
      rethrow;
    }
  }
}
