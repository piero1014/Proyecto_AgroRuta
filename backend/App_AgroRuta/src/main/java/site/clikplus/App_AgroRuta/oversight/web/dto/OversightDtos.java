package site.clikplus.App_AgroRuta.oversight.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Vistas de supervision para administrador y fiscalizador (ADR-048, contracts/domain-contracts.md §15).
 * Campos nulos = dato no registrado. Los campos marcados "solo ADMIN" llegan nulos al fiscalizador.
 */
public final class OversightDtos {

    private OversightDtos() {
    }

    // ------------------------------------------------------------------ panel

    public record Dashboard(Instant generatedAt, LocalDate from, LocalDate to, String productType, String granularity,
            ParticipantKpis participants, MarketKpis market, TransportKpis transport, NegotiationKpis negotiations,
            LotKpis lots, List<SeriesPoint> series, List<ProductRow> byProduct) {
    }

    public record ParticipantKpis(long producers, long carriers, long collectors, long total, long active,
            long registeredInPeriod, long registeredLast30Days) {
    }

    /** Estado actual del mercado (instantanea) mas las publicaciones creadas en el periodo. */
    public record MarketKpis(long offersActive, long offersSold, long offersClosed, long offersPublishedInPeriod,
            long offersStale, long needsActive, long needsFulfilled, long needsClosed, long needsPublishedInPeriod) {
    }

    public record TransportKpis(long requestsActive, long requestsInPeriod, long operationsActive, long inTransit,
            long completed, long cancelled, long completedInPeriod) {
    }

    /** averageHoursToAgreement: promedio entre inicio y aceptacion de las negociaciones aceptadas (nulo si no hay). */
    public record NegotiationKpis(long open, long accepted, long rejected, long cancelled, long expired,
            Double averageHoursToAgreement, long acceptedSample) {
    }

    public record LotKpis(long originalLots, long subLots, long registeredInPeriod, Map<String, Long> originalsByStage) {
    }

    /** bucket: YYYY-MM-DD (granularity DAY) o YYYY-MM (MONTH), hora de Lima. */
    public record SeriesPoint(String bucket, long offersPublished, long needsPublished, long lotsRegistered,
            long lotEvents, long agreements, long transportsCompleted) {
    }

    public record ProductRow(String productType, long activeOffers, long activeNeeds, long originalLots,
            long agreementsInPeriod) {
    }

    // ------------------------------------------------------------------ publicaciones

    /**
     * ageDays: dias completos desde la publicacion hasta hoy (o hasta el cierre). ageCategory: RECENT (0-3 dias),
     * NORMAL (4-7), OLD (8-30), VERY_OLD (mas de 30). unitPrice/currency: solo ADMIN.
     */
    public record ListingRow(UUID id, String listingType, String productType, String variety, String quality,
            BigDecimal quantity, BigDecimal availableQuantity, BigDecimal committedQuantity, String unit,
            String priceMode, BigDecimal unitPrice, String currency, UUID participantId, String participantName,
            String participantRole, String actingCapability, String locationDescription, Double latitude,
            Double longitude, Instant createdAt, Instant closedAt, String status, long ageDays, String ageCategory,
            List<String> lotCodes) {
    }

    // ------------------------------------------------------------------ participantes

    /** documentMasked: solo ADMIN. Nunca telefono ni correo. */
    public record ParticipantRow(UUID id, String displayName, String role, String participantType, String status,
            Instant registeredAt, String locationDescription, String operationZone, Double latitude, Double longitude,
            String documentMasked, String businessType, List<String> mainProducts, String vehicleType,
            BigDecimal vehicleCapacity, String vehicleCapacityUnit, boolean hasProfile, ParticipantStats stats) {
    }

    public record ParticipantStats(long lotsRegistered, long offersPublished, long offersActive, long sales,
            long needsPublished, long needsActive, long purchases, long transportsCompleted, long transportsActive,
            long transportRequests, Instant lastActivityAt) {
    }

    // ------------------------------------------------------------------ historial

    /**
     * Evento del historial general, compuesto de los registros reales (eventos de lote, publicaciones,
     * negociaciones, acuerdos, transportes, entregas y altas). category: LOT | MARKET | NEGOTIATION | COMMERCE |
     * TRANSPORT | USERS.
     */
    public record ActivityRow(Instant occurredAt, String category, String type, String title, UUID participantId,
            String participantName, UUID counterpartId, String counterpartName, String productType, UUID lotId,
            String lotCode, String locationDescription, BigDecimal quantity, String unit, String entityType,
            UUID entityId) {
    }

    public record ActivitySummary(LocalDate from, LocalDate to, String granularity, Map<String, Long> byCategory,
            Map<String, Long> byType, List<ActivityBucket> series) {
    }

    public record ActivityBucket(String bucket, Map<String, Long> byCategory, long total) {
    }

    // ------------------------------------------------------------------ lotes y trazabilidad

    /** stage: REGISTERED | SCHEDULED | IN_TRANSPORT | DELIVERED (derivado de los transportes registrados). */
    public record LotRow(UUID id, String code, String productType, String variety, BigDecimal quantity,
            BigDecimal availableQuantity, String unit, String producerName, UUID registrantParticipantId,
            String registrantName, String locationDescription, Double latitude, Double longitude,
            LocalDate productionDate, LocalDate harvestDate, Instant createdAt, UUID parentLotId, UUID rootLotId,
            String rootLotCode, boolean original, String stage, long transportCount) {
    }

    public record Place(String description, Double latitude, Double longitude) {
    }

    public record LotRef(UUID id, String code, UUID parentLotId, int depth, BigDecimal quantity, String unit,
            Instant createdAt) {
    }

    public record Origin(String producerName, UUID registrantParticipantId, String registrantName,
            String registrantRole, Place location, LocalDate productionDate, LocalDate harvestDate,
            Instant registeredAt) {
    }

    /**
     * Paso de la linea temporal (eventos de lote realmente registrados). stage: ORIGIN | COMMERCE | DISPATCH |
     * TRANSIT | MOVEMENT | RECEPTION | DELIVERY | GENEALOGY | CORRECTION | OTHER. operationId: transporte o acuerdo
     * relacionado; counterpartName: transportista (transporte) o comprador (acuerdo) cuando se conoce.
     */
    public record TimelineEntry(UUID eventId, Instant occurredAt, Instant recordedAt, String stage, String eventType,
            String description, String lotCode, int lotDepth, String actorName, String source, Place location,
            Place from, Place to, BigDecimal quantity, String unit, UUID operationId, String operationKind,
            String counterpartName, boolean publicVisible) {
    }

    public record TrackPoint(double latitude, double longitude, Instant capturedAt, Instant receivedAt,
            Double gpsAccuracyMeters, String source) {
    }

    public record DeliveryTrace(UUID receiverParticipantId, String receiverName, String receiverCapability,
            Instant deliveredAt, String receptionStatus, BigDecimal deliveredQuantity, BigDecimal rejectedQuantity,
            String unit, String observations) {
    }

    public record CarriedLot(UUID lotId, String lotCode, BigDecimal quantity, String unit) {
    }

    /** trackingPoints: ordenados por captura (maximo 2000; trackingTruncated indica si hubo mas). */
    public record TransportTrace(UUID id, String status, UUID carrierParticipantId, String carrierName,
            UUID shipperParticipantId, String shipperName, String origin, String destination, String vehiclePlate,
            String vehicleType, String driverName, List<CarriedLot> lots, Instant createdAt, Instant startedAt,
            Instant arrivedAt, Instant deliveredAt, Instant completedAt, Instant cancelledAt, long trackingPointCount,
            boolean trackingTruncated, List<TrackPoint> trackingPoints, DeliveryTrace delivery) {
    }

    /** unitPrice/totalAmount/currency: solo ADMIN. */
    public record AgreementTrace(UUID id, UUID sellerParticipantId, String sellerName, String sellerCapability,
            UUID buyerParticipantId, String buyerName, String buyerCapability, String productType,
            List<CarriedLot> lots, Instant acceptedAt, String status, BigDecimal unitPrice, BigDecimal totalAmount,
            String currency) {
    }

    /** missingData: avisos de informacion no registrada (no se infieren datos faltantes). */
    public record LotTraceability(Instant generatedAt, LotRow lot, String publicTraceabilityUrl, Origin origin,
            List<LotRef> lineage, List<LotRef> descendants, List<TimelineEntry> timeline,
            List<TransportTrace> transports, List<AgreementTrace> agreements, List<String> missingData) {
    }

    // ------------------------------------------------------------------ mapa

    /** Punto del mapa de supervision: origen de lote, publicacion activa o ultima posicion de un transporte activo. */
    public record MapPoint(String kind, UUID id, String label, String productType, double latitude,
            double longitude, String status, Instant at, String reference) {
    }
}
