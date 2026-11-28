import '../../core/ui/components.dart';
import '../../core/util/catalog.dart';
import '../../core/util/json_utils.dart';
import '../transport/transport_models.dart' show PartyRef;

/// Modelos del marketplace (contracts/domain-contracts.md §5.1, §9 y §10). Solo campos del contrato.

abstract final class ListingType {
  static const offer = 'OFFER';
  static const purchaseRequest = 'PURCHASE_REQUEST';
  static const transportOffer = 'TRANSPORT_OFFER';
  static const transportRequest = 'TRANSPORT_REQUEST';
}

/// `ListingStatus`: ACTIVE, FULLY_COMMITTED, CLOSED (no se inventan BORRADOR/VENDIDO).
(String, BadgeTone) listingStatusView(String status) => switch (status) {
      'ACTIVE' => ('Publicado', BadgeTone.positive),
      'FULLY_COMMITTED' => ('Comprometido', BadgeTone.info),
      'CLOSED' => ('Cerrado', BadgeTone.neutral),
      _ => (status, BadgeTone.neutral),
    };

/// `NegotiationStatus` (+ `effectiveStatus`).
(String, BadgeTone) negotiationStatusView(String status) => switch (status) {
      'PENDING' => ('Pendiente', BadgeTone.warning),
      'COUNTEROFFERED' => ('Contraoferta', BadgeTone.warning),
      'ACCEPTED' => ('Aceptada', BadgeTone.positive),
      'REJECTED' => ('Rechazada', BadgeTone.danger),
      'CANCELLED' => ('Cancelada', BadgeTone.neutral),
      'EXPIRED' => ('Vencida', BadgeTone.neutral),
      _ => (status, BadgeTone.neutral),
    };

bool isOpenNegotiation(String status) => status == 'PENDING' || status == 'COUNTEROFFERED';

class GeoPlace {
  GeoPlace({required this.description, this.latitude, this.longitude});

  final String description;
  final double? latitude;
  final double? longitude;

  factory GeoPlace.fromJson(Object? v) {
    final j = v is Map<String, dynamic> ? v : const <String, dynamic>{};
    return GeoPlace(
      description: j['description'] as String? ?? '',
      latitude: parseNum(j['latitude']),
      longitude: parseNum(j['longitude']),
    );
  }

  Map<String, dynamic> toJson() => {'description': description.trim(), 'latitude': latitude, 'longitude': longitude};
}

/// `ProductListingSummary` de `GET /product-listings` (oferta o demanda).
class ProductListing {
  ProductListing({
    required this.id,
    required this.listingType,
    required this.participantId,
    required this.actingCapability,
    required this.productType,
    this.variety,
    required this.quantity,
    required this.availableQuantity,
    required this.unit,
    this.quality,
    required this.locationDescription,
    this.date,
    this.priceMode,
    this.price,
    this.currency,
    this.lotCount = 0,
    required this.status,
    this.createdAt,
    this.terms,
    this.latitude,
    this.longitude,
  });

  final String id;
  final String listingType;
  final String participantId;
  final String actingCapability;
  final String productType;
  final String? variety;
  final double quantity;
  final double availableQuantity;
  final String unit;
  final String? quality;
  final String locationDescription;

  /// `availableFrom` (oferta) o `requiredAt` (demanda).
  final DateTime? date;
  final String? priceMode;

  /// `unitPrice` (oferta) o `targetPrice` (demanda; precio máximo).
  final double? price;
  final String? currency;
  final int lotCount;
  final String status;
  final DateTime? createdAt;

  /// Solo en el detalle: `deliveryTerms` (oferta) o `terms` (demanda).
  final String? terms;

  /// (Sprint 7) Coordenadas de recojo (oferta) o entrega (demanda), si se registraron.
  final double? latitude;
  final double? longitude;
  bool get hasCoordinates => latitude != null && longitude != null;

  bool get isOffer => listingType == ListingType.offer;
  ProductInfo get product => productInfo(productType);

  factory ProductListing.fromSummary(Map<String, dynamic> j) {
    final isOffer = j['listingType'] == ListingType.offer;
    return ProductListing(
      id: j['id'] as String,
      listingType: j['listingType'] as String,
      participantId: j['participantId'] as String,
      actingCapability: j['actingCapability'] as String? ?? '',
      productType: j['productType'] as String,
      variety: j['variety'] as String?,
      quantity: parseNumReq(j['quantity']),
      availableQuantity: parseNum(j['availableQuantity']) ?? parseNumReq(j['quantity']),
      unit: j['unit'] as String,
      quality: j['quality'] as String?,
      locationDescription: j['locationDescription'] as String? ?? '',
      date: parseIsoDate(isOffer ? j['availableFrom'] : j['requiredAt']),
      priceMode: j['priceMode'] as String?,
      price: parseNum(j['price']),
      currency: j['currency'] as String?,
      lotCount: (j['lotCount'] as num?)?.toInt() ?? 0,
      status: j['status'] as String,
      createdAt: parseInstant(j['createdAt']),
      latitude: parseNum(j['latitude']),
      longitude: parseNum(j['longitude']),
    );
  }

  /// `ProductOfferResponse` de `GET /offers/{id}`.
  factory ProductListing.fromOffer(Map<String, dynamic> j) => ProductListing(
        id: j['id'] as String,
        listingType: ListingType.offer,
        participantId: j['sellerParticipantId'] as String,
        actingCapability: j['actingCapability'] as String? ?? '',
        productType: j['productType'] as String,
        variety: j['variety'] as String?,
        quantity: parseNumReq(j['quantity']),
        availableQuantity: parseNumReq(j['availableQuantity']),
        unit: j['unit'] as String,
        quality: j['qualityGrade'] as String?,
        locationDescription: GeoPlace.fromJson(j['pickupLocation']).description,
        date: parseIsoDate(j['availableFrom']),
        priceMode: j['priceMode'] as String?,
        price: parseNum(j['unitPrice']),
        currency: j['currency'] as String?,
        lotCount: (j['items'] as List? ?? const []).length,
        status: j['status'] as String,
        createdAt: parseInstant(j['createdAt']),
        terms: j['deliveryTerms'] as String?,
        latitude: GeoPlace.fromJson(j['pickupLocation']).latitude,
        longitude: GeoPlace.fromJson(j['pickupLocation']).longitude,
      );

  /// `PurchaseRequestResponse` de `GET /purchase-requests/{id}`.
  factory ProductListing.fromPurchaseRequest(Map<String, dynamic> j) => ProductListing(
        id: j['id'] as String,
        listingType: ListingType.purchaseRequest,
        participantId: j['buyerParticipantId'] as String,
        actingCapability: j['actingCapability'] as String? ?? '',
        productType: j['productType'] as String,
        variety: j['variety'] as String?,
        quantity: parseNumReq(j['requestedQuantity']),
        availableQuantity: parseNumReq(j['availableQuantity']),
        unit: j['unit'] as String,
        quality: j['qualityRequirements'] as String?,
        locationDescription: GeoPlace.fromJson(j['deliveryLocation']).description,
        date: parseIsoDate(j['requiredAt']),
        price: parseNum(j['targetPrice']),
        currency: j['currency'] as String?,
        status: j['status'] as String,
        createdAt: parseInstant(j['createdAt']),
        terms: j['terms'] as String?,
        latitude: GeoPlace.fromJson(j['deliveryLocation']).latitude,
        longitude: GeoPlace.fromJson(j['deliveryLocation']).longitude,
      );
}

/// `TransportListingSummary` de `GET /transport-listings` y detalle de solicitud/oferta de transporte.
class TransportListing {
  TransportListing({
    required this.id,
    required this.listingType,
    required this.participantId,
    this.actingCapability,
    this.vehicleType,
    this.cargoDescription,
    this.productType,
    required this.quantity,
    required this.unit,
    required this.originDescription,
    this.destinationDescription,
    this.date,
    this.refrigeration = false,
    this.price,
    this.pricingBasis,
    this.currency,
    required this.status,
    this.createdAt,
    this.specialRequirements,
    this.relatedCommercialAgreementId,
    this.latitude,
    this.longitude,
  });

  final String id;
  final String listingType;
  final String participantId;
  final String? actingCapability;
  final String? vehicleType;
  final String? cargoDescription;
  final String? productType;
  final double quantity;
  final String unit;
  final String originDescription;
  final String? destinationDescription;

  /// `requiredDate` (solicitud) o `availableFrom` (oferta).
  final DateTime? date;
  final bool refrigeration;

  /// `targetPrice` de la solicitud = precio sugerido por quien la publica.
  final double? price;
  final String? pricingBasis;
  final String? currency;
  final String status;
  final DateTime? createdAt;
  final String? specialRequirements;
  final String? relatedCommercialAgreementId;

  /// (Sprint 7) Coordenadas del origen (recojo o zona), si se registraron.
  final double? latitude;
  final double? longitude;
  bool get hasCoordinates => latitude != null && longitude != null;

  bool get isRequest => listingType == ListingType.transportRequest;

  factory TransportListing.fromSummary(Map<String, dynamic> j) => TransportListing(
        id: j['id'] as String,
        listingType: j['listingType'] as String,
        participantId: j['participantId'] as String,
        actingCapability: j['actingCapability'] as String?,
        vehicleType: j['vehicleType'] as String?,
        cargoDescription: j['cargoDescription'] as String?,
        quantity: parseNumReq(j['quantity']),
        unit: j['unit'] as String,
        originDescription: j['originDescription'] as String? ?? '',
        destinationDescription: j['destinationDescription'] as String?,
        date: parseIsoDate(j['requiredDate'] ?? j['availableFrom']),
        refrigeration: j['refrigeration'] as bool? ?? false,
        price: parseNum(j['price']),
        pricingBasis: j['pricingBasis'] as String?,
        currency: j['currency'] as String?,
        status: j['status'] as String,
        createdAt: parseInstant(j['createdAt']),
        latitude: parseNum(j['latitude']),
        longitude: parseNum(j['longitude']),
      );

  /// `TransportRequestResponse` de `GET /transport-requests/{id}`.
  factory TransportListing.fromRequest(Map<String, dynamic> j) => TransportListing(
        id: j['id'] as String,
        listingType: ListingType.transportRequest,
        participantId: j['requesterParticipantId'] as String,
        actingCapability: j['actingCapability'] as String?,
        cargoDescription: j['cargoDescription'] as String?,
        productType: j['productType'] as String?,
        quantity: parseNumReq(j['quantity']),
        unit: j['unit'] as String,
        originDescription: GeoPlace.fromJson(j['pickupLocation']).description,
        destinationDescription: GeoPlace.fromJson(j['deliveryLocation']).description,
        date: parseIsoDate(j['requiredDate']),
        refrigeration: j['refrigerationRequired'] as bool? ?? false,
        price: parseNum(j['targetPrice']),
        pricingBasis: j['pricingBasis'] as String?,
        currency: j['currency'] as String?,
        status: j['status'] as String,
        createdAt: parseInstant(j['createdAt']),
        specialRequirements: j['specialRequirements'] as String?,
        relatedCommercialAgreementId: j['relatedCommercialAgreementId'] as String?,
        latitude: GeoPlace.fromJson(j['pickupLocation']).latitude,
        longitude: GeoPlace.fromJson(j['pickupLocation']).longitude,
      );

  /// `TransportOfferResponse` de `GET /transport-offers/{id}`.
  factory TransportListing.fromOffer(Map<String, dynamic> j) => TransportListing(
        id: j['id'] as String,
        listingType: ListingType.transportOffer,
        participantId: j['carrierParticipantId'] as String,
        actingCapability: 'CARRIER',
        vehicleType: j['vehicleType'] as String?,
        quantity: parseNumReq(j['capacityQuantity']),
        unit: j['capacityUnit'] as String,
        originDescription: GeoPlace.fromJson(j['operatingZone']).description,
        destinationDescription: j['routesDescription'] as String?,
        date: parseIsoDate(j['availableFrom']),
        refrigeration: j['refrigerated'] as bool? ?? false,
        price: parseNum(j['rate']),
        pricingBasis: j['pricingBasis'] as String?,
        currency: j['currency'] as String?,
        status: j['status'] as String,
        createdAt: parseInstant(j['createdAt']),
      );
}

class Proposal {
  Proposal({
    required this.id,
    required this.sequenceNumber,
    required this.proposedByParticipantId,
    required this.quantity,
    required this.unit,
    required this.unitPrice,
    this.pricingBasis,
    required this.currency,
    this.totalAmount,
    this.message,
    this.createdAt,
  });

  final String id;
  final int sequenceNumber;
  final String proposedByParticipantId;
  final double quantity;
  final String unit;
  final double unitPrice;
  final String? pricingBasis;
  final String currency;
  final double? totalAmount;
  final String? message;
  final DateTime? createdAt;

  factory Proposal.fromJson(Map<String, dynamic> j) => Proposal(
        id: j['id'] as String,
        sequenceNumber: (j['sequenceNumber'] as num).toInt(),
        proposedByParticipantId: j['proposedByParticipantId'] as String,
        quantity: parseNumReq(j['quantity']),
        unit: j['unit'] as String,
        unitPrice: parseNumReq(j['unitPrice']),
        pricingBasis: j['pricingBasis'] as String?,
        currency: j['currency'] as String? ?? 'PEN',
        totalAmount: parseNum(j['totalAmount']),
        message: j['message'] as String?,
        createdAt: parseInstant(j['createdAt']),
      );
}

/// `NegotiationResponse` (§10).
class Negotiation {
  Negotiation({
    required this.id,
    required this.market,
    required this.listingId,
    required this.requester,
    required this.recipient,
    required this.status,
    required this.effectiveStatus,
    this.awaitingResponseFrom,
    required this.proposals,
    this.commercialAgreementId,
    this.logisticsAgreementId,
    this.closeReason,
    this.createdAt,
    this.updatedAt,
  });

  final String id;

  /// `PRODUCT` | `TRANSPORT`.
  final String market;
  final String listingId;
  final PartyRef requester;
  final PartyRef recipient;
  final String status;
  final String effectiveStatus;
  final String? awaitingResponseFrom;
  final List<Proposal> proposals;
  final String? commercialAgreementId;
  final String? logisticsAgreementId;
  final String? closeReason;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  bool get isOpen => isOpenNegotiation(effectiveStatus);
  Proposal? get last => proposals.isEmpty ? null : proposals.last;
  bool isMyTurn(String me) => isOpen && awaitingResponseFrom == me;
  String counterpartOf(String me) => requester.participantId == me ? recipient.participantId : requester.participantId;

  factory Negotiation.fromJson(Map<String, dynamic> j) {
    final proposals = parseList(j['proposals'], Proposal.fromJson)..sort((a, b) => a.sequenceNumber.compareTo(b.sequenceNumber));
    return Negotiation(
      id: j['id'] as String,
      market: j['market'] as String,
      listingId: j['listingId'] as String,
      requester: PartyRef.fromJson(j['requester'] as Map<String, dynamic>),
      recipient: PartyRef.fromJson(j['recipient'] as Map<String, dynamic>),
      status: j['status'] as String,
      effectiveStatus: j['effectiveStatus'] as String? ?? j['status'] as String,
      awaitingResponseFrom: j['awaitingResponseFrom'] as String?,
      proposals: proposals,
      commercialAgreementId: j['commercialAgreementId'] as String?,
      logisticsAgreementId: j['logisticsAgreementId'] as String?,
      closeReason: j['closeReason'] as String?,
      createdAt: parseInstant(j['createdAt']),
      updatedAt: parseInstant(j['updatedAt']),
    );
  }
}

/// `CommercialAgreementResponse` (campos que muestra la app).
class CommercialAgreement {
  CommercialAgreement({
    required this.id,
    required this.seller,
    required this.buyer,
    required this.productType,
    required this.quantity,
    required this.unit,
    this.unitPrice,
    this.currency,
    this.totalAmount,
    required this.status,
    this.acceptedAt,
  });

  final String id;
  final PartyRef seller;
  final PartyRef buyer;
  final String productType;
  final double quantity;
  final String unit;
  final double? unitPrice;
  final String? currency;
  final double? totalAmount;
  final String status;
  final DateTime? acceptedAt;

  factory CommercialAgreement.fromJson(Map<String, dynamic> j) => CommercialAgreement(
        id: j['id'] as String,
        seller: PartyRef.fromJson(j['seller'] as Map<String, dynamic>),
        buyer: PartyRef.fromJson(j['buyer'] as Map<String, dynamic>),
        productType: j['productType'] as String,
        quantity: parseNumReq(j['quantity']),
        unit: j['unit'] as String,
        unitPrice: parseNum(j['unitPrice']),
        currency: j['currency'] as String?,
        totalAmount: parseNum(j['totalAmount']),
        status: j['status'] as String,
        acceptedAt: parseInstant(j['acceptedAt']),
      );
}

/// `MapParticipant` de `GET /map/participants` (ADR-047): solo quienes aceptaron aparecer en el mapa.
/// Ubicación aproximada (3 decimales); nunca incluye teléfono, documento ni correo.
class MapParticipant {
  MapParticipant({
    required this.participantId,
    required this.displayName,
    required this.role,
    required this.locationDescription,
    this.operationZone,
    required this.latitude,
    required this.longitude,
    this.mainProducts = const [],
    this.vehicleType,
    this.vehicleCapacity,
    this.vehicleCapacityUnit,
    this.activeListings = 0,
  });

  final String participantId;
  final String displayName;

  /// `PRODUCER` | `CARRIER` | `COLLECTOR`.
  final String role;
  final String locationDescription;
  final String? operationZone;
  final double latitude;
  final double longitude;
  final List<String> mainProducts;
  final String? vehicleType;
  final double? vehicleCapacity;
  final String? vehicleCapacityUnit;
  final int activeListings;

  factory MapParticipant.fromJson(Map<String, dynamic> j) => MapParticipant(
        participantId: j['participantId'] as String,
        displayName: j['displayName'] as String,
        role: j['role'] as String,
        locationDescription: j['locationDescription'] as String? ?? '',
        operationZone: j['operationZone'] as String?,
        latitude: parseNumReq(j['latitude']),
        longitude: parseNumReq(j['longitude']),
        mainProducts: (j['mainProducts'] as List? ?? const []).cast<String>(),
        vehicleType: j['vehicleType'] as String?,
        vehicleCapacity: parseNum(j['vehicleCapacity']),
        vehicleCapacityUnit: j['vehicleCapacityUnit'] as String?,
        activeListings: (j['activeListings'] as num?)?.toInt() ?? 0,
      );
}