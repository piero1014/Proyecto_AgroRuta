package site.clikplus.App_AgroRuta.transport.domain;

import java.math.BigDecimal;
import java.util.UUID;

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
import jakarta.persistence.Table;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;

/** Lote transportado y cantidad. Conserva lote, padre y lote original (genealogia del Sprint 2). */
@Entity
@Table(name = "transport_operation_lots")
public class TransportOperationLot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transport_operation_id", nullable = false)
    private TransportOperation operation;

    @Column(name = "item_order", nullable = false)
    private int itemOrder;

    @Column(name = "lot_id", nullable = false)
    private UUID lotId;

    @Column(name = "lot_code", nullable = false, length = 40)
    private String lotCode;

    @Column(name = "parent_lot_id")
    private UUID parentLotId;

    @Column(name = "root_lot_id", nullable = false)
    private UUID rootLotId;

    @Column(name = "root_lot_code", nullable = false, length = 40)
    private String rootLotCode;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private LotUnit unit;

    protected TransportOperationLot() {
        // JPA
    }

    TransportOperationLot(TransportOperation operation, int itemOrder, ProductLot lot, String rootLotCode,
            BigDecimal quantity) {
        this.operation = operation;
        this.itemOrder = itemOrder;
        this.lotId = lot.getId();
        this.lotCode = lot.getCode();
        this.parentLotId = lot.getParentLotId();
        this.rootLotId = lot.getRootLotId();
        this.rootLotCode = rootLotCode;
        this.quantity = quantity;
        this.unit = lot.getUnit();
    }

    public UUID getId() {
        return id;
    }

    public int getItemOrder() {
        return itemOrder;
    }

    public UUID getLotId() {
        return lotId;
    }

    public String getLotCode() {
        return lotCode;
    }

    public UUID getParentLotId() {
        return parentLotId;
    }

    public UUID getRootLotId() {
        return rootLotId;
    }

    public String getRootLotCode() {
        return rootLotCode;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public LotUnit getUnit() {
        return unit;
    }
}
