/** Tipos de los DTO de contracts/domain-contracts.md. Solo se declaran los campos documentados. */

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type Unit = 'KG' | 'T' | 'BOX' | 'UNIT';

export interface Location {
  description: string;
  latitude?: number | null;
  longitude?: number | null;
}

/** §2.1 LotSummaryResponse (+ campos aditivos de Sprint 2/3). */
export interface LotSummary {
  id: string;
  code: string;
  productType: string;
  variety: string | null;
  quantity: number;
  unit: Unit;
  locationDescription: string;
  producerName: string;
  productionDate: string | null;
  harvestDate: string | null;
  createdAt: string;
  parentLotId: string | null;
  traceabilityStatus: string;
  availableQuantity?: number;
  committedQuantity?: number;
  rootLotId?: string;
}

/** §2.1 LotResponse. */
export interface Lot {
  id: string;
  code: string;
  productType: string;
  variety: string | null;
  quantity: number;
  unit: Unit;
  productionLocation: Location;
  producerName: string;
  productionDate: string | null;
  harvestDate: string | null;
  createdAt: string;
  parentLotId: string | null;
  traceabilityStatus: string;
  publicTraceabilityUrl: string | null;
  availableQuantity?: number;
  committedQuantity?: number;
  rootLotId?: string;
}

/** §4.1 LotEventResponse (vista operativa). */
export interface LotEvent {
  id: string;
  lotId: string;
  lotCode: string;
  eventType: string;
  source: 'USER' | 'SYSTEM';
  occurredAt: string;
  recordedAt: string;
  description: string;
  location: Location | null;
  fromLocation: Location | null;
  toLocation: Location | null;
  quantity: number | null;
  unit: Unit | null;
  actorName: string | null;
  publicVisible: boolean;
  relatedLotId: string | null;
  relatedEventId: string | null;
  relatedOperationId: string | null;
}

export interface LotRef {
  id: string;
  code: string;
  parentLotId: string | null;
  depth: number;
  quantity: number;
  availableQuantity: number;
  unit: Unit;
  createdAt: string;
}

export interface GenealogyNode extends LotRef {
  children: GenealogyNode[];
}

/** §4.2 GenealogyResponse. */
export interface Genealogy {
  lot: LotRef;
  originalLot: LotRef;
  parentLot: LotRef | null;
  ancestors: LotRef[];
  children: LotRef[];
  tree: GenealogyNode;
  events: LotEvent[];
}

/** §3 PublicTraceability (Sprint 1 + Sprint 2). */
export interface PublicEvent {
  /** (ADR-050) Título para el consumidor. */
  title?: string;
  type: string;
  occurredAt: string;
  locationDescription: string | null;
  description: string;
  lotCode?: string;
  fromLocationDescription?: string | null;
  toLocationDescription?: string | null;
}

export interface PublicTraceability {
  lotCode: string;
  product: { type: string; variety: string | null };
  origin: { publicProducerName: string; locationDescription: string };
  productionDate: string | null;
  harvestDate: string | null;
  quantity: { value: number; unit: Unit };
  events: PublicEvent[];
  genealogy?: {
    isSubLot: boolean;
    originalLotCode: string;
    parentLotCode: string | null;
    lineage: string[];
    subLotCount: number;
  };
  lastUpdatedAt: string;
  // ---- Aditivos (Sprint 9, ADR-050); opcionales para tolerar backends anteriores ----
  registeredAt?: string;
  status?: { code: 'REGISTERED' | 'SCHEDULED' | 'IN_TRANSPORT' | 'DELIVERED'; label: string };
  timeSinceRegistration?: { days: number };
  /** Tiempo en mercado (no es la edad del producto); null si nunca se ofreció. */
  marketAge?: { firstPublishedAt: string; until: string | null; days: number; onMarket: boolean } | null;
  conditionEstimate?: {
    level: 'RECENT' | 'NORMAL' | 'PROLONGED' | 'EXTENDED' | 'INSUFFICIENT_DATA';
    label: string;
    confidence: 'MEDIUM' | 'LOW' | null;
    referenceType: 'HARVEST' | 'PRODUCTION' | null;
    referenceDate: string | null;
    elapsedDays: number | null;
    factors: string[];
    method: string;
    disclaimer: string;
  };
  route?: {
    legs: {
      status: string;
      statusLabel: string;
      originDescription: string;
      destinationDescription: string;
      startedAt: string | null;
      arrivedAt: string | null;
      deliveredAt: string | null;
      durationMinutes: number | null;
      registeredPoints: number;
      points: { latitude: number; longitude: number; capturedAt: string; label: string | null }[];
    }[];
    precisionNote: string;
  };
  environment?: {
    variable: 'AIR_TEMPERATURE' | 'RELATIVE_HUMIDITY';
    unit: 'CELSIUS' | 'PERCENT';
    scope: string;
    sourceType: string;
    measured: boolean;
    min: number;
    max: number;
    average: number;
    count: number;
    firstCapturedAt: string;
    lastCapturedAt: string;
    interpretation: string;
  }[];
}

/** §8 Participant. */
export interface Participant {
  id: string;
  displayName: string;
  participantType: 'PRODUCER' | 'INTERMEDIARY' | 'CARRIER';
  capabilities: string[];
  status: 'ACTIVE' | 'INACTIVE';
  registeredAt: string;
}

export const TRANSPORT_STATUSES = [
  'PENDING',
  'ASSIGNED',
  'READY',
  'IN_TRANSIT',
  'ARRIVED',
  'DELIVERED',
  'COMPLETED',
  'CANCELLED',
] as const;
export type TransportStatus = (typeof TRANSPORT_STATUSES)[number];

export interface TransportLot {
  lotId: string;
  lotCode: string;
  parentLotId: string | null;
  rootLotId: string;
  rootLotCode: string;
  subLot: boolean;
  quantity: number;
  unit: Unit;
}

/** §6.1 TransportOperationResponse. */
export interface TransportOperation {
  id: string;
  logisticsAgreementId: string;
  relatedCommercialAgreementId: string | null;
  carrierParticipantId: string;
  shipperParticipantId: string;
  status: TransportStatus;
  allowedActions: string[];
  cargoDescription: string;
  quantity: number;
  unit: Unit;
  origin: string;
  destination: string;
  plannedPickupAt: string | null;
  plannedDeliveryAt: string | null;
  trackingIntervalMinutes: number;
  vehicle: { plate: string; vehicleType: string; description?: string | null } | null;
  driverName: string | null;
  lots: TransportLot[];
  assignedAt: string | null;
  readyAt: string | null;
  startedAt: string | null;
  arrivedAt: string | null;
  deliveredAt: string | null;
  completedAt: string | null;
  cancelledAt: string | null;
  cancelReason: string | null;
  createdAt: string;
  updatedAt: string;
}

/** §6.2 TrackingPoint (respuesta). */
export interface TrackingPoint {
  id: string;
  transportOperationId: string;
  clientPointId: string;
  latitude: number;
  longitude: number;
  capturedAt: string;
  receivedAt: string;
  gpsAccuracyMeters: number | null;
  speed: number | null;
  source: 'DEVICE_GPS' | 'DEVICE_NETWORK' | 'MANUAL_ENTRY';
  deviceReference: string | null;
}

/** §6.3 EnvironmentalObservation (respuesta de consulta). */
export interface EnvironmentalObservation {
  id: string;
  variable: 'AIR_TEMPERATURE' | 'RELATIVE_HUMIDITY';
  value: number;
  unit: 'CELSIUS' | 'PERCENT';
  scope: 'OUTDOOR_AMBIENT' | 'CARGO_COMPARTMENT';
  sourceType: 'PHYSICAL_SENSOR' | 'MANUAL_READING' | 'WEATHER_ESTIMATE';
  sensorReference?: string | null;
  provider?: string | null;
  capturedAt: string;
  receivedAt?: string;
  measured: boolean;
  interpretation: string;
}

/** §6.4 DeliveryResponse. */
export interface Delivery {
  id: string;
  transportOperationId: string;
  receiver: { participantId: string; capability: string };
  deliveredAt: string;
  recordedAt: string;
  receptionStatus: 'ACCEPTED' | 'ACCEPTED_WITH_OBSERVATIONS' | 'PARTIAL' | 'REJECTED';
  observations: string | null;
  lots: {
    lotId: string;
    lotCode: string;
    rootLotId: string;
    transportedQuantity: number;
    deliveredQuantity: number;
    rejectedQuantity: number;
    unit: Unit;
  }[];
}

// ---- Sprint 5: autenticación (§11) ----
export type Role = 'ADMIN' | 'REGULATOR' | 'OPERATOR';

export interface AuthUser {
  id: string;
  username: string;
  role: Role;
  participantId: string | null;
  participantDisplayName: string | null;
  status: 'ACTIVE' | 'DISABLED';
  createdAt: string;
  lastLoginAt: string | null;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresAt: string;
  user: AuthUser;
}

// ---- Sprint 5: reportes agregados (§12) ----
export interface StatusCount {
  group: string;
  status: string;
  count: number;
}

export interface ReportSummary {
  generatedAt: string;
  from: string | null;
  to: string | null;
  lots: {
    originalLots: number;
    subLots: number;
    byProduct: { productType: string; unit: Unit; originalLots: number; subLots: number; registeredQuantity: number }[];
  };
  marketplace: {
    productListings: StatusCount[];
    transportListings: StatusCount[];
    negotiations: StatusCount[];
    commercialAgreementsByStatus: Record<string, number>;
    agreedQuantityByUnit: { unit: Unit; quantity: number }[];
    logisticsAgreementsByStatus: Record<string, number>;
  };
  transport: {
    operationsByStatus: Record<string, number>;
    deliveriesByReceptionStatus: Record<string, number>;
    deliveredByUnit: { unit: Unit; transported: number; delivered: number; notReceived: number }[];
    tracking: { points: number; averageAccuracyMeters: number | null; operationsWithPoints: number };
    observationsBySource: Record<string, number>;
  };
  monthly: { month: string; originalLots: number; transportsStarted: number; transportsCompleted: number; commercialAgreements: number }[];
}

// ---- Marketplace (§5.1, §9, §10): vistas de administración de solo lectura ----
export interface PartyRef {
  participantId: string;
  capability: string;
}

export interface ProductListingSummary {
  id: string;
  listingType: 'OFFER' | 'PURCHASE_REQUEST';
  participantId: string;
  actingCapability: string;
  productType: string;
  variety: string | null;
  quantity: number;
  availableQuantity: number;
  unit: Unit;
  locationDescription: string;
  priceMode: string | null;
  price: number | null;
  currency: string | null;
  lotCount: number;
  status: string;
  createdAt: string;
}

export interface TransportListingSummary {
  id: string;
  listingType: 'TRANSPORT_OFFER' | 'TRANSPORT_REQUEST';
  participantId: string;
  actingCapability: string;
  vehicleType: string | null;
  cargoDescription: string | null;
  quantity: number;
  unit: Unit;
  originDescription: string;
  destinationDescription: string | null;
  availableFrom: string | null;
  requiredDate: string | null;
  refrigeration?: boolean;
  status: string;
  createdAt?: string;
}

export interface Negotiation {
  id: string;
  market: 'PRODUCT' | 'TRANSPORT';
  listingId: string;
  requester: PartyRef;
  recipient: PartyRef;
  status: string;
  effectiveStatus: string;
  proposals: { id: string; sequenceNumber: number; proposedByParticipantId: string; quantity: number; unit: Unit;
    unitPrice: number; currency: string; totalAmount: number; createdAt: string }[];
  createdAt: string;
  closedAt: string | null;
}

export interface CommercialAgreement {
  id: string;
  seller: PartyRef;
  buyer: PartyRef;
  productType: string;
  variety: string | null;
  quantity: number;
  unit: Unit;
  unitPrice: number;
  currency: string;
  totalAmount: number;
  lots: { lotId: string; lotCode: string; quantity: number; unit: Unit }[];
  status: string;
  acceptedAt: string;
}

export interface LogisticsAgreement {
  id: string;
  carrier: PartyRef;
  shipper: PartyRef;
  cargoDescription: string;
  quantity: number;
  unit: Unit;
  pickupLocationDescription: string;
  deliveryLocationDescription: string;
  serviceDate: string;
  refrigerationRequired: boolean;
  totalAmount: number;
  currency: string;
  relatedCommercialAgreementId: string | null;
  status: string;
  acceptedAt: string;
}
