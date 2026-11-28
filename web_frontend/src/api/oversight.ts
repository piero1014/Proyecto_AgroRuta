/**
 * Supervisión (ADMIN y REGULATOR) y gestión (ADMIN): contracts/domain-contracts.md §15–§16, ADR-048/049.
 * Campos null = dato no registrado. Los marcados "solo ADMIN" llegan null al fiscalizador.
 */
import type { PageResponse } from './types';

export interface Dashboard {
  generatedAt: string;
  from: string;
  to: string;
  productType: string | null;
  granularity: 'DAY' | 'MONTH';
  participants: { producers: number; carriers: number; collectors: number; total: number; active: number; registeredInPeriod: number; registeredLast30Days: number };
  market: {
    offersActive: number;
    offersSold: number;
    offersClosed: number;
    offersPublishedInPeriod: number;
    offersStale: number;
    needsActive: number;
    needsFulfilled: number;
    needsClosed: number;
    needsPublishedInPeriod: number;
  };
  transport: { requestsActive: number; requestsInPeriod: number; operationsActive: number; inTransit: number; completed: number; cancelled: number; completedInPeriod: number };
  negotiations: { open: number; accepted: number; rejected: number; cancelled: number; expired: number; averageHoursToAgreement: number | null; acceptedSample: number };
  lots: { originalLots: number; subLots: number; registeredInPeriod: number; originalsByStage: Record<string, number> };
  series: { bucket: string; offersPublished: number; needsPublished: number; lotsRegistered: number; lotEvents: number; agreements: number; transportsCompleted: number }[];
  byProduct: { productType: string; activeOffers: number; activeNeeds: number; originalLots: number; agreementsInPeriod: number }[];
}

export type AgeCategory = 'RECENT' | 'NORMAL' | 'OLD' | 'VERY_OLD';

export interface ListingRow {
  id: string;
  listingType: 'OFFER' | 'PURCHASE_REQUEST';
  productType: string;
  variety: string | null;
  quality: string | null;
  quantity: number;
  availableQuantity: number;
  committedQuantity: number;
  unit: string;
  priceMode: string | null;
  /** solo ADMIN */
  unitPrice: number | null;
  currency: string | null;
  participantId: string;
  participantName: string;
  participantRole: string;
  actingCapability: string;
  locationDescription: string;
  latitude: number | null;
  longitude: number | null;
  createdAt: string;
  closedAt: string | null;
  status: string;
  ageDays: number;
  ageCategory: AgeCategory;
  lotCodes: string[];
}

export interface ParticipantStats {
  lotsRegistered: number;
  offersPublished: number;
  offersActive: number;
  sales: number;
  needsPublished: number;
  needsActive: number;
  purchases: number;
  transportsCompleted: number;
  transportsActive: number;
  transportRequests: number;
  lastActivityAt: string | null;
}

export interface ParticipantRow {
  id: string;
  displayName: string;
  role: 'PRODUCER' | 'CARRIER' | 'COLLECTOR';
  participantType: string;
  status: 'ACTIVE' | 'INACTIVE';
  registeredAt: string;
  locationDescription: string | null;
  operationZone: string | null;
  latitude: number | null;
  longitude: number | null;
  /** solo ADMIN, enmascarado */
  documentMasked: string | null;
  businessType: string | null;
  mainProducts: string[];
  vehicleType: string | null;
  vehicleCapacity: number | null;
  vehicleCapacityUnit: string | null;
  hasProfile: boolean;
  stats: ParticipantStats;
}

export interface ActivityRow {
  occurredAt: string;
  category: 'LOT' | 'MARKET' | 'NEGOTIATION' | 'COMMERCE' | 'TRANSPORT' | 'USERS';
  type: string;
  title: string;
  participantId: string | null;
  participantName: string | null;
  counterpartId: string | null;
  counterpartName: string | null;
  productType: string | null;
  lotId: string | null;
  lotCode: string | null;
  locationDescription: string | null;
  quantity: number | null;
  unit: string | null;
  entityType: string;
  entityId: string;
}

export interface ActivitySummary {
  from: string;
  to: string;
  granularity: 'DAY' | 'MONTH';
  byCategory: Record<string, number>;
  byType: Record<string, number>;
  series: { bucket: string; byCategory: Record<string, number>; total: number }[];
}

export type LotStage = 'REGISTERED' | 'SCHEDULED' | 'IN_TRANSPORT' | 'DELIVERED';

export interface LotRow {
  id: string;
  code: string;
  productType: string;
  variety: string | null;
  quantity: number;
  availableQuantity: number;
  unit: string;
  producerName: string;
  registrantParticipantId: string | null;
  registrantName: string | null;
  locationDescription: string;
  latitude: number | null;
  longitude: number | null;
  productionDate: string | null;
  harvestDate: string | null;
  createdAt: string;
  parentLotId: string | null;
  rootLotId: string;
  rootLotCode: string;
  original: boolean;
  stage: LotStage;
  transportCount: number;
}

export interface Place {
  description: string | null;
  latitude: number | null;
  longitude: number | null;
}

export interface TimelineEntry {
  eventId: string;
  occurredAt: string;
  recordedAt: string;
  stage: string;
  eventType: string;
  description: string;
  lotCode: string;
  lotDepth: number;
  actorName: string | null;
  source: string;
  location: Place | null;
  from: Place | null;
  to: Place | null;
  quantity: number | null;
  unit: string | null;
  operationId: string | null;
  operationKind: 'TRANSPORT' | 'COMMERCIAL_AGREEMENT' | null;
  counterpartName: string | null;
  publicVisible: boolean;
}

export interface TrackPoint {
  latitude: number;
  longitude: number;
  capturedAt: string;
  receivedAt: string;
  gpsAccuracyMeters: number | null;
  source: string;
}

export interface CarriedLot {
  lotId: string;
  lotCode: string;
  quantity: number;
  unit: string;
}

export interface TransportTrace {
  id: string;
  status: string;
  carrierParticipantId: string;
  carrierName: string;
  shipperParticipantId: string;
  shipperName: string;
  origin: string;
  destination: string;
  vehiclePlate: string | null;
  vehicleType: string | null;
  driverName: string | null;
  lots: CarriedLot[];
  createdAt: string;
  startedAt: string | null;
  arrivedAt: string | null;
  deliveredAt: string | null;
  completedAt: string | null;
  cancelledAt: string | null;
  trackingPointCount: number;
  trackingTruncated: boolean;
  trackingPoints: TrackPoint[];
  delivery: {
    receiverParticipantId: string;
    receiverName: string;
    receiverCapability: string;
    deliveredAt: string;
    receptionStatus: string;
    deliveredQuantity: number | null;
    rejectedQuantity: number | null;
    unit: string | null;
    observations: string | null;
  } | null;
}

export interface AgreementTrace {
  id: string;
  sellerParticipantId: string;
  sellerName: string;
  sellerCapability: string;
  buyerParticipantId: string;
  buyerName: string;
  buyerCapability: string;
  productType: string;
  lots: CarriedLot[];
  acceptedAt: string;
  status: string;
  unitPrice: number | null;
  totalAmount: number | null;
  currency: string | null;
}

export interface LotRef {
  id: string;
  code: string;
  parentLotId: string | null;
  depth: number;
  quantity: number;
  unit: string;
  createdAt: string;
}

export interface LotTraceability {
  generatedAt: string;
  lot: LotRow;
  publicTraceabilityUrl: string | null;
  origin: {
    producerName: string;
    registrantParticipantId: string | null;
    registrantName: string | null;
    registrantRole: string | null;
    location: Place;
    productionDate: string | null;
    harvestDate: string | null;
    registeredAt: string;
  };
  lineage: LotRef[];
  descendants: LotRef[];
  timeline: TimelineEntry[];
  transports: TransportTrace[];
  agreements: AgreementTrace[];
  missingData: string[];
}

export interface MapPoint {
  kind: 'LOT_ORIGIN' | 'OFFER' | 'NEED' | 'TRANSPORT';
  id: string;
  label: string;
  productType: string | null;
  latitude: number;
  longitude: number;
  status: string;
  at: string;
  reference: string | null;
}

export interface AuditEntry {
  id: string;
  occurredAt: string;
  userId: string | null;
  username: string;
  role: string;
  action: string;
  entityType: string;
  entityId: string | null;
  details: string | null;
}

export interface RetentionCategory {
  key: string;
  label: string;
  count: number;
  deletable: boolean;
  reason: string;
}

export interface RetentionPreview {
  before: string;
  latestAllowed: string;
  minAgeDays: number;
  selected: string[];
  deletable: RetentionCategory[];
  protectedData: RetentionCategory[];
  total: number;
}

export interface PurgeResult {
  before: string;
  deleted: Record<string, number>;
  total: number;
  auditId: string;
}

export type Query = Record<string, string | number | boolean | null | undefined>;
export type Paged<T> = PageResponse<T>;
