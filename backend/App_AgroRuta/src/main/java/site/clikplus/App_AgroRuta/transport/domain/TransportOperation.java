package site.clikplus.App_AgroRuta.transport.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import site.clikplus.App_AgroRuta.logistics.domain.LogisticsAgreement;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;

/**
 * Ejecucion de un acuerdo logistico (TransportOperation del contrato). Registra custodia y ubicacion fisica;
 * no transfiere la propiedad de la mercancia ni modifica cantidades comerciales.
 */
@Entity
@Table(name = "transport_operations")
public class TransportOperation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "logistics_agreement_id", nullable = false)
    private UUID logisticsAgreementId;

    @Column(name = "carrier_participant_id", nullable = false)
    private UUID carrierParticipantId;

    @Column(name = "shipper_participant_id", nullable = false)
    private UUID shipperParticipantId;

    @Column(name = "related_commercial_agreement_id")
    private UUID relatedCommercialAgreementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TransportOperationStatus status;

    @Column(name = "cargo_description", nullable = false, length = 200)
    private String cargoDescription;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private LotUnit unit;

    @Column(name = "origin_description", nullable = false, length = 255)
    private String originDescription;

    @Column(name = "destination_description", nullable = false, length = 255)
    private String destinationDescription;

    @Column(name = "planned_pickup_at")
    private Instant plannedPickupAt;

    @Column(name = "planned_delivery_at")
    private Instant plannedDeliveryAt;

    @Column(name = "tracking_interval_minutes", nullable = false)
    private int trackingIntervalMinutes;

    @Column(name = "vehicle_plate", length = 10)
    private String vehiclePlate;

    @Column(name = "vehicle_type", length = 50)
    private String vehicleType;

    @Column(name = "vehicle_description", length = 200)
    private String vehicleDescription;

    @Column(name = "driver_name", length = 150)
    private String driverName;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    @Column(name = "ready_at")
    private Instant readyAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "arrived_at")
    private Instant arrivedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "operation", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("itemOrder ASC")
    private List<TransportOperationLot> lots = new ArrayList<>();

    protected TransportOperation() {
        // JPA
    }

    public TransportOperation(LogisticsAgreement agreement, int trackingIntervalMinutes, Instant plannedPickupAt,
            Instant plannedDeliveryAt, Instant now) {
        this.logisticsAgreementId = agreement.getId();
        this.carrierParticipantId = agreement.getCarrierParticipantId();
        this.shipperParticipantId = agreement.getShipperParticipantId();
        this.relatedCommercialAgreementId = agreement.getRelatedCommercialAgreementId();
        this.status = TransportOperationStatus.PENDING;
        this.cargoDescription = agreement.getCargoDescription();
        this.quantity = agreement.getQuantity();
        this.unit = agreement.getUnit();
        this.originDescription = agreement.getPickupLocationDescription();
        this.destinationDescription = agreement.getDeliveryLocationDescription();
        this.plannedPickupAt = plannedPickupAt;
        this.plannedDeliveryAt = plannedDeliveryAt;
        this.trackingIntervalMinutes = trackingIntervalMinutes;
        this.createdAt = now;
        this.updatedAt = now;
    }

    // ------------------------------------------------------------------ transiciones

    public boolean isIn(Set<TransportOperationStatus> statuses) {
        return statuses.contains(status);
    }

    public void assignVehicle(String plate, String type, String description, String driver, Instant now) {
        require(Set.of(TransportOperationStatus.PENDING, TransportOperationStatus.ASSIGNED,
                TransportOperationStatus.READY));
        this.vehiclePlate = plate;
        this.vehicleType = type;
        this.vehicleDescription = description;
        this.driverName = driver;
        this.assignedAt = now;
        if (status == TransportOperationStatus.PENDING) {
            status = TransportOperationStatus.ASSIGNED;
        }
        updatedAt = now;
    }

    public void replaceLots(List<LotLine> lines) {
        require(Set.of(TransportOperationStatus.PENDING, TransportOperationStatus.ASSIGNED,
                TransportOperationStatus.READY));
        lots.clear();
        for (LotLine line : lines) {
            lots.add(new TransportOperationLot(this, lots.size(), line.lot(), line.rootLotCode(), line.quantity()));
        }
    }

    public void markReady(Instant now) {
        require(Set.of(TransportOperationStatus.ASSIGNED, TransportOperationStatus.READY));
        status = TransportOperationStatus.READY;
        readyAt = now;
        updatedAt = now;
    }

    public void start(Instant at, Instant now) {
        require(Set.of(TransportOperationStatus.READY));
        status = TransportOperationStatus.IN_TRANSIT;
        startedAt = at;
        updatedAt = now;
    }

    public void arrive(Instant at, Instant now) {
        require(Set.of(TransportOperationStatus.IN_TRANSIT));
        status = TransportOperationStatus.ARRIVED;
        arrivedAt = at;
        updatedAt = now;
    }

    public void markDelivered(Instant at, Instant now) {
        require(Set.of(TransportOperationStatus.ARRIVED));
        status = TransportOperationStatus.DELIVERED;
        deliveredAt = at;
        updatedAt = now;
    }

    public void complete(Instant at, Instant now) {
        require(Set.of(TransportOperationStatus.DELIVERED));
        status = TransportOperationStatus.COMPLETED;
        completedAt = at;
        updatedAt = now;
    }

    public void cancel(String reason, Instant now) {
        require(TransportOperationStatus.CANCELLABLE);
        status = TransportOperationStatus.CANCELLED;
        cancelledAt = now;
        cancelReason = reason;
        updatedAt = now;
    }

    private void require(Set<TransportOperationStatus> allowed) {
        if (!allowed.contains(status)) {
            throw new IllegalStateException("Transicion no permitida desde " + status);
        }
    }

    /** Ventana valida para puntos GPS: desde el inicio hasta la llegada (o sin limite si aun esta en ruta). */
    public boolean trackingWindowContains(Instant capturedAt) {
        return startedAt != null && !capturedAt.isBefore(startedAt)
                && (arrivedAt == null || !capturedAt.isAfter(arrivedAt));
    }

    /** Ventana valida para observaciones ambientales: desde el inicio hasta la entrega (incluye la recepcion). */
    public boolean observationWindowContains(Instant capturedAt) {
        return startedAt != null && !capturedAt.isBefore(startedAt)
                && (deliveredAt == null || !capturedAt.isAfter(deliveredAt));
    }

    public boolean isCarrier(UUID participantId) {
        return carrierParticipantId.equals(participantId);
    }

    public BigDecimal totalLotQuantity() {
        return lots.stream().map(TransportOperationLot::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Linea de carga ya validada. */
    public record LotLine(ProductLot lot, String rootLotCode, BigDecimal quantity) {
    }

    // ------------------------------------------------------------------ getters

    public UUID getId() {
        return id;
    }

    public UUID getLogisticsAgreementId() {
        return logisticsAgreementId;
    }

    public UUID getCarrierParticipantId() {
        return carrierParticipantId;
    }

    public UUID getShipperParticipantId() {
        return shipperParticipantId;
    }

    public UUID getRelatedCommercialAgreementId() {
        return relatedCommercialAgreementId;
    }

    public TransportOperationStatus getStatus() {
        return status;
    }

    public String getCargoDescription() {
        return cargoDescription;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public LotUnit getUnit() {
        return unit;
    }

    public String getOriginDescription() {
        return originDescription;
    }

    public String getDestinationDescription() {
        return destinationDescription;
    }

    public Instant getPlannedPickupAt() {
        return plannedPickupAt;
    }

    public Instant getPlannedDeliveryAt() {
        return plannedDeliveryAt;
    }

    public int getTrackingIntervalMinutes() {
        return trackingIntervalMinutes;
    }

    public String getVehiclePlate() {
        return vehiclePlate;
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public String getVehicleDescription() {
        return vehicleDescription;
    }

    public String getDriverName() {
        return driverName;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Instant getReadyAt() {
        return readyAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getArrivedAt() {
        return arrivedAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<TransportOperationLot> getLots() {
        return List.copyOf(lots);
    }
}
