import '../../core/api/api_client.dart';
import '../../core/util/json_utils.dart';
import 'transport_models.dart';

/// Endpoints de ejecución del transporte (contracts/api-conventions.md, "Sprint 4") y acuerdos
/// logísticos (Sprint 3). No se usa ningún endpoint fuera del contrato.
class TransportApi {
  TransportApi(this._api);

  final ApiClient _api;

  TransportOperation _op(Object? body) => TransportOperation.fromJson(body as Map<String, dynamic>);

  /// `GET /transport-operations?participantId=&status=` — operaciones donde el participante es
  /// transportista o contratante.
  Future<PageResult<TransportOperation>> listOperations({String? participantId, String? status, int page = 0, int size = 50}) async {
    final body = await _api.get('/transport-operations',
        query: {'participantId': participantId, 'status': status, 'page': page, 'size': size});
    return PageResult.fromJson(body as Map<String, dynamic>, TransportOperation.fromJson);
  }

  Future<TransportOperation> getOperation(String id) async => _op(await _api.get('/transport-operations/$id'));

  /// `GET /logistics-agreements?participantId=&status=`.
  Future<PageResult<LogisticsAgreement>> listLogisticsAgreements({String? participantId, String? status, int size = 50}) async {
    final body = await _api.get('/logistics-agreements', query: {'participantId': participantId, 'status': status, 'size': size});
    return PageResult.fromJson(body as Map<String, dynamic>, LogisticsAgreement.fromJson);
  }

  Future<LogisticsAgreement> getLogisticsAgreement(String id) async =>
      LogisticsAgreement.fromJson(await _api.get('/logistics-agreements/$id') as Map<String, dynamic>);

  /// `POST /logistics-agreements/{id}/transport-operations` (solo el transportista).
  Future<TransportOperation> createOperation(
    String logisticsAgreementId, {
    required String participantId,
    int? trackingIntervalMinutes,
    DateTime? plannedPickupAt,
    DateTime? plannedDeliveryAt,
  }) async =>
      _op(await _api.post('/logistics-agreements/$logisticsAgreementId/transport-operations', {
        'participantId': participantId,
        'trackingIntervalMinutes': ?trackingIntervalMinutes,
        if (plannedPickupAt != null) 'plannedPickupAt': toIsoUtc(plannedPickupAt),
        if (plannedDeliveryAt != null) 'plannedDeliveryAt': toIsoUtc(plannedDeliveryAt),
      }));

  /// `POST /transport-operations/{id}/assign`: `{ participantId, vehicle, driverName? }`.
  Future<TransportOperation> assign(String id, {required String participantId, required Vehicle vehicle, String? driverName}) async =>
      _op(await _api.post('/transport-operations/$id/assign', {
        'participantId': participantId,
        'vehicle': vehicle.toJson(),
        if (driverName != null && driverName.isNotEmpty) 'driverName': driverName,
      }));

  /// `POST /transport-operations/{id}/prepare`: `{ participantId, lots? }`. Sin `lots` se conserva
  /// la carga precargada desde el acuerdo comercial.
  Future<TransportOperation> prepare(String id, {required String participantId, List<CargoLotInput>? lots}) async =>
      _op(await _api.post('/transport-operations/$id/prepare', {
        'participantId': participantId,
        if (lots != null) 'lots': lots.map((l) => l.toJson()).toList(),
      }));

  Future<TransportOperation> start(String id, {required String participantId, DateTime? occurredAt}) =>
      _milestone(id, 'start', participantId, occurredAt);

  Future<TransportOperation> arrive(String id, {required String participantId, DateTime? occurredAt}) =>
      _milestone(id, 'arrive', participantId, occurredAt);

  Future<TransportOperation> complete(String id, {required String participantId, DateTime? occurredAt}) =>
      _milestone(id, 'complete', participantId, occurredAt);

  Future<TransportOperation> _milestone(String id, String action, String participantId, DateTime? occurredAt) async =>
      _op(await _api.post('/transport-operations/$id/$action', {
        'participantId': participantId,
        if (occurredAt != null) 'occurredAt': toIsoUtc(occurredAt),
      }));

  /// `POST /transport-operations/{id}/cancel`: `{ participantId, reason? }`.
  Future<TransportOperation> cancel(String id, {required String participantId, String? reason}) async =>
      _op(await _api.post('/transport-operations/$id/cancel', {
        'participantId': participantId,
        if (reason != null && reason.isNotEmpty) 'reason': reason,
      }));

  /// `POST /transport-operations/{id}/delivery` (201 `DeliveryResponse`).
  Future<Delivery> confirmDelivery(
    String id, {
    required String receiverParticipantId,
    required String actingCapability,
    required String receptionStatus,
    required List<DeliveredLotInput> lots,
    String? observations,
    DateTime? deliveredAt,
  }) async =>
      Delivery.fromJson(await _api.post('/transport-operations/$id/delivery', {
        'receiverParticipantId': receiverParticipantId,
        'actingCapability': actingCapability,
        if (deliveredAt != null) 'deliveredAt': toIsoUtc(deliveredAt),
        'receptionStatus': receptionStatus,
        'lots': lots.map((l) => l.toJson()).toList(),
        if (observations != null && observations.trim().isNotEmpty) 'observations': observations.trim(),
      }) as Map<String, dynamic>);

  /// `GET /transport-operations/{id}/delivery` (404 `DELIVERY_NOT_FOUND` si aún no hay entrega).
  Future<Delivery> getDelivery(String id) async =>
      Delivery.fromJson(await _api.get('/transport-operations/$id/delivery') as Map<String, dynamic>);

  /// Comprador del acuerdo comercial vinculado (`GET /commercial-agreements/{id}` → `buyer`); es el
  /// otro receptor autorizado de la entrega además del contratante (contracts §6.4).
  Future<PartyRef> getCommercialAgreementBuyer(String commercialAgreementId) async {
    final body = await _api.get('/commercial-agreements/$commercialAgreementId') as Map<String, dynamic>;
    return PartyRef.fromJson(body['buyer'] as Map<String, dynamic>);
  }

  /// `GET /lots/{id}`: datos operativos mínimos para armar la carga cuando no hay lotes precargados.
  Future<LotInfo> getLot(String lotId) async => LotInfo.fromJson(await _api.get('/lots/$lotId') as Map<String, dynamic>);
}

/// Subconjunto de `LotResponse` (contracts §2.1) que usa la preparación de carga.
class LotInfo {
  LotInfo({required this.id, required this.code, required this.productType, required this.quantity, required this.availableQuantity, required this.committedQuantity, required this.unit, required this.traceabilityStatus});

  final String id;
  final String code;
  final String productType;
  final double quantity;
  final double availableQuantity;
  final double committedQuantity;
  final String unit;
  final String traceabilityStatus;

  factory LotInfo.fromJson(Map<String, dynamic> j) => LotInfo(
        id: j['id'] as String,
        code: j['code'] as String,
        productType: j['productType'] as String,
        quantity: (j['quantity'] as num).toDouble(),
        availableQuantity: (j['availableQuantity'] as num? ?? 0).toDouble(),
        committedQuantity: (j['committedQuantity'] as num? ?? 0).toDouble(),
        unit: j['unit'] as String,
        traceabilityStatus: j['traceabilityStatus'] as String,
      );
}
