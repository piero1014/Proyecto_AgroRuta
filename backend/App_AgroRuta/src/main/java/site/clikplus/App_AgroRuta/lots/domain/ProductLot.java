package site.clikplus.App_AgroRuta.lots.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * Lote de produccion: unidad base de trazabilidad.
 * <ul>
 * <li>{@code id}: UUID interno asignado en la aplicacion (necesario para que un lote original sea su
 * propia raiz {@code rootLotId}); nunca se codifica en el QR.</li>
 * <li>{@code code}: codigo legible y unico (ej. LOT-2026-000001).</li>
 * <li>{@code quantity}: cantidad con la que se origino el lote; no cambia.</li>
 * <li>{@code availableQuantity}: cantidad aun no asignada a sublotes. Se reduce al dividir.</li>
 * <li>{@code parentLotId}/{@code rootLotId}: genealogia; un sublote conserva padre y lote original.</li>
 * <li>El token publico vive en {@code publicaccess.PublicLotToken}, separado del lote.</li>
 * </ul>
 */
@Entity
@Table(name = "product_lots")
public class ProductLot implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 40)
    private String code;

    @Column(name = "product_type", nullable = false, length = 50)
    private String productType;

    @Column(name = "variety", length = 50)
    private String variety;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(name = "available_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal availableQuantity;

    /** (Sprint 3) Cantidad comprometida en acuerdos comerciales activos; ya no esta disponible. */
    @Column(name = "committed_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal committedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private LotUnit unit;

    @Column(name = "location_description", nullable = false, length = 255)
    private String locationDescription;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    /** Nombre del productor autorizado para mostrarse publicamente. */
    @Column(name = "producer_name", nullable = false, length = 150)
    private String producerName;

    @Column(name = "production_date")
    private LocalDate productionDate;

    @Column(name = "harvest_date")
    private LocalDate harvestDate;

    @Column(name = "parent_lot_id")
    private UUID parentLotId;

    @Column(name = "root_lot_id", nullable = false)
    private UUID rootLotId;

    @Enumerated(EnumType.STRING)
    @Column(name = "traceability_status", nullable = false, length = 20)
    private TraceabilityStatus traceabilityStatus;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Participante autenticado que registro el lote (ADR-042). Nulo en lotes anteriores a la autenticacion. */
    @Column(name = "registered_by_participant_id")
    private UUID registeredByParticipantId;

    @Transient
    private boolean newEntity = true;

    protected ProductLot() {
        // JPA
    }

    /** Lote original (raiz de su genealogia). */
    public ProductLot(String code, String productType, String variety, BigDecimal quantity, LotUnit unit,
            String locationDescription, Double latitude, Double longitude, String producerName,
            LocalDate productionDate, LocalDate harvestDate, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.code = code;
        this.productType = productType;
        this.variety = variety;
        this.quantity = quantity;
        this.availableQuantity = quantity;
        this.committedQuantity = BigDecimal.ZERO;
        this.unit = unit;
        this.locationDescription = locationDescription;
        this.latitude = latitude;
        this.longitude = longitude;
        this.producerName = producerName;
        this.productionDate = productionDate;
        this.harvestDate = harvestDate;
        this.parentLotId = null;
        this.rootLotId = this.id;
        this.traceabilityStatus = TraceabilityStatus.ACTIVE;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    /**
     * Crea un sublote. Hereda producto, origen, productor y fechas del padre (no se reinicia la fecha de
     * cosecha ni se pierde procedencia), conserva el lote original y usa la misma unidad.
     */
    public static ProductLot subLotOf(ProductLot parent, String code, BigDecimal quantity, Instant createdAt) {
        ProductLot child = new ProductLot(code, parent.productType, parent.variety, quantity, parent.unit,
                parent.locationDescription, parent.latitude, parent.longitude, parent.producerName,
                parent.productionDate, parent.harvestDate, createdAt);
        child.parentLotId = parent.id;
        child.rootLotId = parent.rootLotId;
        return child;
    }

    /** Reserva cantidad del disponible para sublotes. El llamador valida antes; esto es una salvaguarda. */
    public void allocateForSubdivision(BigDecimal amount, Instant when) {
        if (amount.signum() <= 0 || amount.compareTo(availableQuantity) > 0) {
            throw new IllegalStateException("Cantidad a asignar fuera del disponible del lote " + code);
        }
        this.availableQuantity = availableQuantity.subtract(amount);
        this.updatedAt = when;
    }

    /**
     * (Sprint 3) Compromete cantidad para un acuerdo comercial: sale del disponible, por lo que ya no puede
     * dividirse ni comprometerse en otro acuerdo. El llamador debe tener el lote bloqueado.
     */
    public void commitForSale(BigDecimal amount, Instant when) {
        if (amount.signum() <= 0 || amount.compareTo(availableQuantity) > 0) {
            throw new IllegalStateException("Cantidad a comprometer fuera del disponible del lote " + code);
        }
        this.availableQuantity = availableQuantity.subtract(amount);
        this.committedQuantity = committedQuantity.add(amount);
        this.updatedAt = when;
    }

    /** (Sprint 3) Libera cantidad comprometida (cancelacion de acuerdo): vuelve al disponible. */
    public void releaseCommitment(BigDecimal amount, Instant when) {
        if (amount.signum() <= 0 || amount.compareTo(committedQuantity) > 0) {
            throw new IllegalStateException("Cantidad a liberar fuera de lo comprometido del lote " + code);
        }
        this.committedQuantity = committedQuantity.subtract(amount);
        this.availableQuantity = availableQuantity.add(amount);
        this.updatedAt = when;
    }

    /** Marca el lote como actualizado (p. ej. al registrar un evento). */
    public void touch(Instant when) {
        if (when.isAfter(updatedAt)) {
            this.updatedAt = when;
        }
    }

    public boolean isOriginal() {
        return parentLotId == null;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        this.newEntity = false;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getProductType() {
        return productType;
    }

    public String getVariety() {
        return variety;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getAvailableQuantity() {
        return availableQuantity;
    }

    public BigDecimal getCommittedQuantity() {
        return committedQuantity;
    }

    public LotUnit getUnit() {
        return unit;
    }

    public String getLocationDescription() {
        return locationDescription;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public String getProducerName() {
        return producerName;
    }

    public LocalDate getProductionDate() {
        return productionDate;
    }

    public LocalDate getHarvestDate() {
        return harvestDate;
    }

    public UUID getParentLotId() {
        return parentLotId;
    }

    public UUID getRootLotId() {
        return rootLotId;
    }

    public TraceabilityStatus getTraceabilityStatus() {
        return traceabilityStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public UUID getRegisteredByParticipantId() {
        return registeredByParticipantId;
    }

    public void markRegisteredBy(UUID participantId) {
        this.registeredByParticipantId = participantId;
    }
}
