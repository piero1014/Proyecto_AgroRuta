package site.clikplus.App_AgroRuta.marketplace.domain;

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

/** Cantidad de un lote concreto comprometida en un acuerdo. Conserva lote, lote original y codigo. */
@Entity
@Table(name = "commercial_agreement_lots")
public class CommercialAgreementLot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agreement_id", nullable = false)
    private CommercialAgreement agreement;

    @Column(name = "listing_item_id", nullable = false)
    private UUID listingItemId;

    @Column(name = "lot_id", nullable = false)
    private UUID lotId;

    @Column(name = "lot_code", nullable = false, length = 40)
    private String lotCode;

    @Column(name = "root_lot_id", nullable = false)
    private UUID rootLotId;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private LotUnit unit;

    protected CommercialAgreementLot() {
        // JPA
    }

    CommercialAgreementLot(CommercialAgreement agreement, UUID listingItemId, UUID lotId, String lotCode,
            UUID rootLotId, BigDecimal quantity, LotUnit unit) {
        this.agreement = agreement;
        this.listingItemId = listingItemId;
        this.lotId = lotId;
        this.lotCode = lotCode;
        this.rootLotId = rootLotId;
        this.quantity = quantity;
        this.unit = unit;
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingItemId() {
        return listingItemId;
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

    public BigDecimal getQuantity() {
        return quantity;
    }

    public LotUnit getUnit() {
        return unit;
    }
}
