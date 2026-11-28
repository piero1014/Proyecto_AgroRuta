package site.clikplus.App_AgroRuta.marketplace.domain;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Linea de una oferta: referencia a un lote (original o sublote) y la cantidad ofrecida de ese lote. */
@Entity
@Table(name = "product_listing_lots")
public class ProductListingLot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false)
    private ProductListing listing;

    @Column(name = "item_order", nullable = false)
    private int itemOrder;

    @Column(name = "lot_id", nullable = false)
    private UUID lotId;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(name = "committed_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal committedQuantity;

    protected ProductListingLot() {
        // JPA
    }

    ProductListingLot(ProductListing listing, int itemOrder, UUID lotId, BigDecimal quantity) {
        this.listing = listing;
        this.itemOrder = itemOrder;
        this.lotId = lotId;
        this.quantity = quantity;
        this.committedQuantity = BigDecimal.ZERO;
    }

    public BigDecimal remaining() {
        return quantity.subtract(committedQuantity);
    }

    public void commit(BigDecimal amount) {
        if (amount.compareTo(remaining()) > 0) {
            throw new IllegalStateException("Cantidad a comprometer supera lo ofrecido del lote");
        }
        committedQuantity = committedQuantity.add(amount);
    }

    public void release(BigDecimal amount) {
        if (amount.compareTo(committedQuantity) > 0) {
            throw new IllegalStateException("Cantidad a liberar supera lo comprometido de la linea");
        }
        committedQuantity = committedQuantity.subtract(amount);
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

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getCommittedQuantity() {
        return committedQuantity;
    }
}
