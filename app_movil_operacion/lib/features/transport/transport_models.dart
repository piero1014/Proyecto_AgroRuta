import '../../core/util/json_utils.dart';

/// Estados `TransportOperationStatus` tal como los define el backend (contracts §6.1, ADR-028).
/// Incluye `DELIVERED`, que existe en el backend entre `ARRIVED` y `COMPLETED`.
class TransportStatus {
  TransportStatus._();
  static const pending = 'PENDING';
  static const assigned = 'ASSIGNED';
  static const ready = 'READY';
  static const inTransit = 'IN_TRANSIT';
  static const arrived = 'ARRIVED';
  static const delivered = 'DELIVERED';
  static const completed = 'COMPLETED';
  static const cancelled = 'CANCELLED';

  static const all = [pending, assigned, ready, inTransit, arrived, delivered, completed, cancelled];

  static String label(String s) => switch (s) {
        pending => 'Pendiente',
        assigned => 'Asignado',
        ready => 'Listo para salir',
        inTransit => 'En tránsito',
        arrived => 'Llegó a destino',
        delivered => 'Entregado',
        completed => 'Completado',
        cancelled => 'Cancelado',
        _ => s,
      };
}

/// Valores de `allowedActions` que devuelve el backend.
class TransportAction {
  TransportAction._();
  static const assign = 'ASSIGN';
  static const prepare = 'PREPARE';
  static const start = 'START';
  static const cancel = 'CANCEL';
  static const reportTracking = 'REPORT_TRACKING';
  static const reportObservation = 'REPORT_OBSERVATION';
  static const arrive = 'ARRIVE';
  static const confirmDelivery = 'CONFIRM_DELIVERY';
  static const complete = 'COMPLETE';
}

class Vehicle {
  Vehicle({required this.plate, required this.vehicleType, this.description});

  final String plate;
  final String vehicleType;
  final String? description;

  factory Vehicle.fromJson(Map<String, dynamic> j) =>
      Vehicle(plate: j['plate'] as String, vehicleType: j['vehicleType'] as String, description: j['description'] as String?);

  Map<String, dynamic> toJson() => {
        'plate': plate,
        'vehicleType': vehicleType,
        if (description != null && description!.isNotEmpty) 'description': description,
      };
}

/// Elemento de la carga (`CargoLotResponse`).
class CargoLot {
  CargoLot({
    required this.lotId,
    required this.lotCode,
    this.parentLotId,
    required this.rootLotId,
    required this.rootLotCode,
    required this.subLot,
    required this.quantity,
    required this.unit,
  });

  final String lotId;
  final String lotCode;
  final String? parentLotId;
  final String rootLotId;
  final String rootLotCode;
  final bool subLot;
  final double quantity;
  final String unit;

  factory CargoLot.fromJson(Map<String, dynamic> j) => CargoLot(
        lotId: j['lotId'] as String,
        lotCode: j['lotCode'] as String,
        parentLotId: j['parentLotId'] as String?,
        rootLotId: j['rootLotId'] as String,
        rootLotCode: j['rootLotCode'] as String,
        subLot: j['subLot'] as bool? ?? false,
        quantity: parseNumReq(j['quantity']),
        unit: j['unit'] as String,
      );
}

/// `TransportOperationResponse` (contracts §6.1).
class TransportOperation {
  TransportOperation({
    required this.id,
    required this.logisticsAgreementId,
    this.relatedCommercialAgreementId,
    required this.carrierParticipantId,
    required this.shipperParticipantId,
    required this.status,
    required this.allowedActions,
    required this.cargoDescription,
    required this.quantity,
    required this.unit,
    required this.origin,
    required this.destination,
    this.plannedPickupAt,
    this.plannedDeliveryAt,
    required this.trackingIntervalMinutes,
    this.vehicle,
    this.driverName,
    required this.lots,
    this.assignedAt,
    this.readyAt,
    this.startedAt,
    this.arrivedAt,
    this.deliveredAt,
    this.completedAt,
    this.cancelledAt,
    this.cancelReason,
    this.createdAt,
    this.updatedAt,
  });

  final String id;
  final String logisticsAgreementId;
  final String? relatedCommercialAgreementId;
  final String carrierParticipantId;
  final String shipperParticipantId;
  final String status;
  final List<String> allowedActions;
  final String cargoDescription;
  final double quantity;
  final String unit;
  final String origin;
  final String destination;
  final DateTime? plannedPickupAt;
  final DateTime? plannedDeliveryAt;
  final int trackingIntervalMinutes;
  final Vehicle? vehicle;
  final String? driverName;
  final List<CargoLot> lots;
  final DateTime? assignedAt;
  final DateTime? readyAt;
  final DateTime? startedAt;
  final DateTime? arrivedAt;
  final DateTime? deliveredAt;
  final DateTime? completedAt;
  final DateTime? cancelledAt;
  final String? cancelReason;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  bool allows(String action) => allowedActions.contains(action);

  bool isCarrier(String? participantId) => participantId != null && participantId == carrierParticipantId;

  double get cargoTotal => lots.fold(0.0, (s, l) => s + l.quantity);

  factory TransportOperation.fromJson(Map<String, dynamic> j) => TransportOperation(
        id: j['id'] as String,
        logisticsAgreementId: j['logisticsAgreementId'] as String,
        relatedCommercialAgreementId: j['relatedCommercialAgreementId'] as String?,
        carrierParticipantId: j['carrierParticipantId'] as String,
        shipperParticipantId: j['shipperParticipantId'] as String,
        status: j['status'] as String,
        allowedActions: (j['allowedActions'] as List? ?? const []).cast<String>(),
        cargoDescription: j['cargoDescription'] as String? ?? '',
        quantity: parseNumReq(j['quantity']),
        unit: j['unit'] as String,
        origin: j['origin'] as String? ?? '',
        destination: j['destination'] as String? ?? '',
        plannedPickupAt: parseInstant(j['plannedPickupAt']),
        plannedDeliveryAt: parseInstant(j['plannedDeliveryAt']),
        trackingIntervalMinutes: (j['trackingIntervalMinutes'] as num).toInt(),
        vehicle: j['vehicle'] == null ? null : Vehicle.fromJson(j['vehicle'] as Map<String, dynamic>),
        driverName: j['driverName'] as String?,
        lots: parseList(j['lots'], CargoLot.fromJson),
        assignedAt: parseInstant(j['assignedAt']),
        readyAt: parseInstant(j['readyAt']),
        startedAt: parseInstant(j['startedAt']),
        arrivedAt: parseInstant(j['arrivedAt']),
        deliveredAt: parseInstant(j['deliveredAt']),
        completedAt: parseInstant(j['completedAt']),
        cancelledAt: parseInstant(j['cancelledAt']),
        cancelReason: j['cancelReason'] as String?,
        createdAt: parseInstant(j['createdAt']),
        updatedAt: parseInstant(j['updatedAt']),
      );
}

class PartyRef {
  PartyRef({required this.participantId, this.capability});

  final String participantId;
  final String? capability;

  factory PartyRef.fromJson(Map<String, dynamic> j) =>
      PartyRef(participantId: j['participantId'] as String, capability: j['capability'] as String?);
}

/// `LogisticsAgreementResponse` (contracts §10). Solo se leen los campos que la app muestra.
class LogisticsAgreement {
  LogisticsAgreement({
    required this.id,
    required this.carrier,
    required this.shipper,
    required this.cargoDescription,
    required this.quantity,
    required this.unit,
    required this.pickupLocationDescription,
    required this.deliveryLocationDescription,
    this.serviceDate,
    required this.refrigerationRequired,
    this.totalAmount,
    this.currency,
    this.relatedCommercialAgreementId,
    required this.status,
    this.acceptedAt,
  });

  final String id;
  final PartyRef carrier;
  final PartyRef shipper;
  final String cargoDescription;
  final double quantity;
  final String unit;
  final String pickupLocationDescription;
  final String deliveryLocationDescription;
  final String? serviceDate;
  final bool refrigerationRequired;
  final double? totalAmount;
  final String? currency;
  final String? relatedCommercialAgreementId;
  final String status;
  final DateTime? acceptedAt;

  factory LogisticsAgreement.fromJson(Map<String, dynamic> j) => LogisticsAgreement(
        id: j['id'] as String,
        carrier: PartyRef.fromJson(j['carrier'] as Map<String, dynamic>),
        shipper: PartyRef.fromJson(j['shipper'] as Map<String, dynamic>),
        cargoDescription: j['cargoDescription'] as String? ?? '',
        quantity: parseNumReq(j['quantity']),
        unit: j['unit'] as String,
        pickupLocationDescription: j['pickupLocationDescription'] as String? ?? '',
        deliveryLocationDescription: j['deliveryLocationDescription'] as String? ?? '',
        serviceDate: j['serviceDate'] as String?,
        refrigerationRequired: j['refrigerationRequired'] as bool? ?? false,
        totalAmount: parseNum(j['totalAmount']),
        currency: j['currency'] as String?,
        relatedCommercialAgreementId: j['relatedCommercialAgreementId'] as String?,
        status: j['status'] as String,
        acceptedAt: parseInstant(j['acceptedAt']),
      );
}

/// `receptionStatus` (contracts §6.4).
class ReceptionStatus {
  ReceptionStatus._();
  static const accepted = 'ACCEPTED';
  static const acceptedWithObservations = 'ACCEPTED_WITH_OBSERVATIONS';
  static const partial = 'PARTIAL';
  static const rejected = 'REJECTED';
  static const all = [accepted, acceptedWithObservations, partial, rejected];

  static String label(String s) => switch (s) {
        accepted => 'Aceptada (todo recibido)',
        acceptedWithObservations => 'Aceptada con observaciones',
        partial => 'Parcial',
        rejected => 'Rechazada (nada recibido)',
        _ => s,
      };

  /// Estado coherente con las cantidades, según las reglas del backend (sugerencia para el usuario;
  /// la validación final la hace el backend).
  static String suggest(double transported, double delivered, {bool hasObservations = false}) {
    if (delivered <= 0) return rejected;
    if (delivered < transported) return partial;
    return hasObservations ? acceptedWithObservations : accepted;
  }
}

class DeliveryLot {
  DeliveryLot({
    required this.lotId,
    required this.lotCode,
    required this.rootLotId,
    required this.transportedQuantity,
    required this.deliveredQuantity,
    required this.rejectedQuantity,
    required this.unit,
  });

  final String lotId;
  final String lotCode;
  final String rootLotId;
  final double transportedQuantity;
  final double deliveredQuantity;
  final double rejectedQuantity;
  final String unit;

  factory DeliveryLot.fromJson(Map<String, dynamic> j) => DeliveryLot(
        lotId: j['lotId'] as String,
        lotCode: j['lotCode'] as String,
        rootLotId: j['rootLotId'] as String,
        transportedQuantity: parseNumReq(j['transportedQuantity']),
        deliveredQuantity: parseNumReq(j['deliveredQuantity']),
        rejectedQuantity: parseNumReq(j['rejectedQuantity']),
        unit: j['unit'] as String,
      );
}

/// `DeliveryResponse` (contracts §6.4).
class Delivery {
  Delivery({
    required this.id,
    required this.transportOperationId,
    required this.receiver,
    this.deliveredAt,
    this.recordedAt,
    required this.receptionStatus,
    this.observations,
    required this.lots,
  });

  final String id;
  final String transportOperationId;
  final PartyRef receiver;
  final DateTime? deliveredAt;
  final DateTime? recordedAt;
  final String receptionStatus;
  final String? observations;
  final List<DeliveryLot> lots;

  factory Delivery.fromJson(Map<String, dynamic> j) => Delivery(
        id: j['id'] as String,
        transportOperationId: j['transportOperationId'] as String,
        receiver: PartyRef.fromJson(j['receiver'] as Map<String, dynamic>),
        deliveredAt: parseInstant(j['deliveredAt']),
        recordedAt: parseInstant(j['recordedAt']),
        receptionStatus: j['receptionStatus'] as String,
        observations: j['observations'] as String?,
        lots: parseList(j['lots'], DeliveryLot.fromJson),
      );
}

/// Línea de la solicitud de entrega.
class DeliveredLotInput {
  DeliveredLotInput(this.lotId, this.deliveredQuantity);

  final String lotId;
  final double deliveredQuantity;

  Map<String, dynamic> toJson() => {'lotId': lotId, 'deliveredQuantity': round3(deliveredQuantity)};
}

/// Línea de carga para `prepare`.
class CargoLotInput {
  CargoLotInput(this.lotId, this.quantity, this.unit);

  final String lotId;
  final double quantity;
  final String unit;

  Map<String, dynamic> toJson() => {'lotId': lotId, 'quantity': round3(quantity), 'unit': unit};
}

/// Página genérica (`PageResponse`).
class PageResult<T> {
  PageResult({required this.content, required this.page, required this.size, required this.totalElements, required this.totalPages});

  final List<T> content;
  final int page;
  final int size;
  final int totalElements;
  final int totalPages;

  factory PageResult.fromJson(Map<String, dynamic> j, T Function(Map<String, dynamic>) f) => PageResult(
        content: parseList(j['content'], f),
        page: (j['page'] as num?)?.toInt() ?? 0,
        size: (j['size'] as num?)?.toInt() ?? 0,
        totalElements: (j['totalElements'] as num?)?.toInt() ?? 0,
        totalPages: (j['totalPages'] as num?)?.toInt() ?? 0,
      );
}
