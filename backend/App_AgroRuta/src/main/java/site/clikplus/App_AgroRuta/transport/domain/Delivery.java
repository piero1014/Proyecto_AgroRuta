package site.clikplus.App_AgroRuta.transport.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;

/**
 * Confirmacion de entrega de una operacion (una sola por operacion). Registra lo recibido por lote; no
 * transfiere la propiedad ni modifica el acuerdo comercial.
 */
@Entity
@Table(name = "deliveries")
public class Delivery {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "transport_operation_id", nullable = false, unique = true)
    private UUID transportOperationId;

    @Column(name = "receiver_participant_id", nullable = false)
    private UUID receiverParticipantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "receiver_capability", nullable = false, length = 20)
    private ParticipantCapability receiverCapability;

    @Column(name = "delivered_at", nullable = false)
    private Instant deliveredAt;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "reception_status", nullable = false, length = 30)
    private ReceptionStatus receptionStatus;

    @Column(name = "observations", length = 1000)
    private String observations;

    @OneToMany(mappedBy = "delivery", cascade = { CascadeType.PERSIST, CascadeType.MERGE })
    private List<DeliveryLot> lots = new ArrayList<>();

    protected Delivery() {
        // JPA
    }

    public Delivery(UUID transportOperationId, UUID receiverId, ParticipantCapability receiverCapability,
            Instant deliveredAt, Instant recordedAt, ReceptionStatus status, String observations) {
        this.transportOperationId = transportOperationId;
        this.receiverParticipantId = receiverId;
        this.receiverCapability = receiverCapability;
        this.deliveredAt = deliveredAt;
        this.recordedAt = recordedAt;
        this.receptionStatus = status;
        this.observations = observations;
    }

    public void addLot(TransportOperationLot transported, BigDecimal delivered) {
        lots.add(new DeliveryLot(this, transported, delivered));
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransportOperationId() {
        return transportOperationId;
    }

    public UUID getReceiverParticipantId() {
        return receiverParticipantId;
    }

    public ParticipantCapability getReceiverCapability() {
        return receiverCapability;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public ReceptionStatus getReceptionStatus() {
        return receptionStatus;
    }

    public String getObservations() {
        return observations;
    }

    public List<DeliveryLot> getLots() {
        return List.copyOf(lots);
    }

    /** Lo recibido de un lote transportado. */
    @Entity
    @Table(name = "delivery_lots")
    public static class DeliveryLot {

        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "delivery_id", nullable = false)
        private Delivery delivery;

        @Column(name = "operation_lot_id", nullable = false)
        private UUID operationLotId;

        @Column(name = "lot_id", nullable = false)
        private UUID lotId;

        @Column(name = "lot_code", nullable = false, length = 40)
        private String lotCode;

        @Column(name = "root_lot_id", nullable = false)
        private UUID rootLotId;

        @Column(name = "transported_quantity", nullable = false, precision = 14, scale = 3)
        private BigDecimal transportedQuantity;

        @Column(name = "delivered_quantity", nullable = false, precision = 14, scale = 3)
        private BigDecimal deliveredQuantity;

        @Enumerated(EnumType.STRING)
        @Column(name = "unit", nullable = false, length = 10)
        private LotUnit unit;

        protected DeliveryLot() {
            // JPA
        }

        DeliveryLot(Delivery delivery, TransportOperationLot transported, BigDecimal delivered) {
            this.delivery = delivery;
            this.operationLotId = transported.getId();
            this.lotId = transported.getLotId();
            this.lotCode = transported.getLotCode();
            this.rootLotId = transported.getRootLotId();
            this.transportedQuantity = transported.getQuantity();
            this.deliveredQuantity = delivered;
            this.unit = transported.getUnit();
        }

        public UUID getLotId() {
            return lotId;
        }

        public String getLotCode() {
            return lotCode;
        }

        public UUID getRootLotId() {
            return rootLotId;
        }

        public BigDecimal getTransportedQuantity() {
            return transportedQuantity;
        }

        public BigDecimal getDeliveredQuantity() {
            return deliveredQuantity;
        }

        public BigDecimal getRejectedQuantity() {
            return transportedQuantity.subtract(deliveredQuantity);
        }

        public LotUnit getUnit() {
            return unit;
        }
    }
}
