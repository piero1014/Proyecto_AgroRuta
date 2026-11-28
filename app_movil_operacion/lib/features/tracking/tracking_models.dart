import '../../core/util/json_utils.dart';

/// `source` de un punto (contracts §6.2). La app solo genera `DEVICE_GPS` (ver ADR en DECISION_LOG).
class TrackingSource {
  TrackingSource._();
  static const deviceGps = 'DEVICE_GPS';
  static const deviceNetwork = 'DEVICE_NETWORK';
  static const manualEntry = 'MANUAL_ENTRY';
}

/// Estado local de un punto en la cola del dispositivo.
class LocalPointStatus {
  LocalPointStatus._();

  /// Capturado y aún sin confirmación del backend (incluye envíos fallidos por red).
  static const pending = 'PENDING';

  /// El backend respondió 200 y el punto no fue rechazado (aceptado o duplicado ya existente).
  static const synced = 'SYNCED';

  /// El backend lo rechazó por validación; no se reintenta (reenviarlo daría el mismo rechazo).
  static const rejected = 'REJECTED';
}

/// Punto GPS guardado en el dispositivo. Solo posición: la temperatura/humedad NO forman parte del
/// punto (contracts §6.2: van en `EnvironmentalObservation`).
class LocalTrackingPoint {
  LocalTrackingPoint({
    required this.clientPointId,
    required this.operationId,
    required this.latitude,
    required this.longitude,
    required this.capturedAt,
    this.gpsAccuracyMeters,
    this.speed,
    this.source = TrackingSource.deviceGps,
    this.deviceReference,
    this.status = LocalPointStatus.pending,
    this.attempts = 0,
    this.lastError,
    DateTime? createdAt,
    this.syncedAt,
  }) : createdAt = createdAt ?? DateTime.now().toUtc();

  final String clientPointId;
  final String operationId;
  final double latitude;
  final double longitude;
  final DateTime capturedAt;
  final double? gpsAccuracyMeters;
  final double? speed;
  final String source;
  final String? deviceReference;
  final String status;
  final int attempts;
  final String? lastError;
  final DateTime createdAt;
  final DateTime? syncedAt;

  /// Cuerpo de cada punto en `POST .../tracking-points`.
  Map<String, dynamic> toApiJson() => {
        'clientPointId': clientPointId,
        'latitude': latitude,
        'longitude': longitude,
        'capturedAt': toIsoUtc(capturedAt),
        if (gpsAccuracyMeters != null) 'gpsAccuracyMeters': gpsAccuracyMeters,
        if (speed != null) 'speed': speed,
        'source': source,
        if (deviceReference != null) 'deviceReference': deviceReference,
      };

  Map<String, Object?> toRow() => {
        'client_point_id': clientPointId,
        'operation_id': operationId,
        'latitude': latitude,
        'longitude': longitude,
        'captured_at': toIsoUtc(capturedAt),
        'gps_accuracy_meters': gpsAccuracyMeters,
        'speed': speed,
        'source': source,
        'device_reference': deviceReference,
        'status': status,
        'attempts': attempts,
        'last_error': lastError,
        'created_at': toIsoUtc(createdAt),
        'synced_at': syncedAt == null ? null : toIsoUtc(syncedAt!),
      };

  factory LocalTrackingPoint.fromRow(Map<String, Object?> r) => LocalTrackingPoint(
        clientPointId: r['client_point_id'] as String,
        operationId: r['operation_id'] as String,
        latitude: (r['latitude'] as num).toDouble(),
        longitude: (r['longitude'] as num).toDouble(),
        capturedAt: DateTime.parse(r['captured_at'] as String).toUtc(),
        gpsAccuracyMeters: (r['gps_accuracy_meters'] as num?)?.toDouble(),
        speed: (r['speed'] as num?)?.toDouble(),
        source: r['source'] as String,
        deviceReference: r['device_reference'] as String?,
        status: r['status'] as String,
        attempts: (r['attempts'] as num?)?.toInt() ?? 0,
        lastError: r['last_error'] as String?,
        createdAt: DateTime.parse(r['created_at'] as String).toUtc(),
        syncedAt: r['synced_at'] == null ? null : DateTime.parse(r['synced_at'] as String).toUtc(),
      );
}

/// Punto tal como lo devuelve el backend (`TrackingPointResponse`).
class TrackingPoint {
  TrackingPoint({
    required this.id,
    required this.transportOperationId,
    this.clientPointId,
    required this.latitude,
    required this.longitude,
    required this.capturedAt,
    required this.receivedAt,
    this.gpsAccuracyMeters,
    this.speed,
    required this.source,
    this.deviceReference,
  });

  final String id;
  final String transportOperationId;
  final String? clientPointId;
  final double latitude;
  final double longitude;
  final DateTime capturedAt;
  final DateTime receivedAt;
  final double? gpsAccuracyMeters;
  final double? speed;
  final String source;
  final String? deviceReference;

  factory TrackingPoint.fromJson(Map<String, dynamic> j) => TrackingPoint(
        id: j['id'] as String,
        transportOperationId: j['transportOperationId'] as String,
        clientPointId: j['clientPointId'] as String?,
        latitude: parseNumReq(j['latitude']),
        longitude: parseNumReq(j['longitude']),
        capturedAt: parseInstant(j['capturedAt'])!,
        receivedAt: parseInstant(j['receivedAt'])!,
        gpsAccuracyMeters: parseNum(j['gpsAccuracyMeters']),
        speed: parseNum(j['speed']),
        source: j['source'] as String,
        deviceReference: j['deviceReference'] as String?,
      );
}

class RejectedItem {
  RejectedItem({required this.index, this.clientId, this.field, required this.message});

  final int index;
  final String? clientId;
  final String? field;
  final String message;

  factory RejectedItem.fromJson(Map<String, dynamic> j) => RejectedItem(
        index: (j['index'] as num).toInt(),
        clientId: j['clientId'] as String?,
        field: j['field'] as String?,
        message: (j['message'] ?? '').toString(),
      );

  @override
  String toString() => field == null ? message : '$field: $message';
}

/// `BatchResult` (puntos GPS y observaciones).
class BatchResult {
  BatchResult({required this.received, required this.accepted, required this.duplicates, required this.rejected});

  final int received;
  final int accepted;
  final int duplicates;
  final List<RejectedItem> rejected;

  factory BatchResult.fromJson(Map<String, dynamic> j) => BatchResult(
        received: (j['received'] as num).toInt(),
        accepted: (j['accepted'] as num).toInt(),
        duplicates: (j['duplicates'] as num).toInt(),
        rejected: parseList(j['rejected'], RejectedItem.fromJson),
      );
}
