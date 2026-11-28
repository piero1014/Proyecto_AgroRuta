package site.clikplus.App_AgroRuta.marketplace.domain;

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
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import site.clikplus.App_AgroRuta.common.commerce.AgreementStatus;
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;

/**
 * Acuerdo de compraventa resultante de aceptar una propuesta. Es independiente de cualquier acuerdo
 * logistico. No incluye pagos ni comisiones (V1): el importe es informativo y el pago ocurre fuera.
 */
@Entity
@Table(name = "commercial_agreements")
public class CommercialAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "negotiation_id", nullable = false, unique = true)
    private UUID negotiationId;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Enumerated(EnumType.STRING)
    @Column(name = "listing_type", nullable = false, length = 20)
    private ProductListingType listingType;

    @Column(name = "seller_participant_id", nullable = false)
    private UUID sellerParticipantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "seller_capability", nullable = false, length = 20)
    private ParticipantCapability sellerCapability;

    @Column(name = "buyer_participant_id", nullable = false)
    private UUID buyerParticipantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "buyer_capability", nullable = false, length = 20)
    private ParticipantCapability buyerCapability;

    @Column(name = "product_type", nullable = false, length = 50)
    private String productType;

    @Column(name = "variety", length = 50)
    private String variety;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private LotUnit unit;

    @Column(name = "unit_price", nullable = false, precision = 14, scale = 4)
    private BigDecimal unitPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "currency", nullable = false, length = 3)
    private Currency currency;

    @Column(name = "total_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "terms", length = 1000)
    private String terms;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AgreementStatus status;

    @Column(name = "accepted_at", nullable = false)
    private Instant acceptedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @OneToMany(mappedBy = "agreement", cascade = { CascadeType.PERSIST, CascadeType.MERGE })
    private List<CommercialAgreementLot> lots = new ArrayList<>();

    protected CommercialAgreement() {
        // JPA
    }

    public CommercialAgreement(UUID negotiationId, ProductListing listing, UUID sellerId,
            ParticipantCapability sellerCapability, UUID buyerId, ParticipantCapability buyerCapability,
            BigDecimal quantity, BigDecimal unitPrice, Currency currency, BigDecimal totalAmount, String terms,
            Instant acceptedAt) {
        this.negotiationId = negotiationId;
        this.listingId = listing.getId();
        this.listingType = listing.getListingType();
        this.sellerParticipantId = sellerId;
        this.sellerCapability = sellerCapability;
        this.buyerParticipantId = buyerId;
        this.buyerCapability = buyerCapability;
        this.productType = listing.getProductType();
        this.variety = listing.getVariety();
        this.quantity = quantity;
        this.unit = listing.getUnit();
        this.unitPrice = unitPrice;
        this.currency = currency;
        this.totalAmount = totalAmount;
        this.terms = terms;
        this.status = AgreementStatus.ACTIVE;
        this.acceptedAt = acceptedAt;
    }

    public void addLot(UUID listingItemId, UUID lotId, String lotCode, UUID rootLotId, BigDecimal lotQuantity) {
        lots.add(new CommercialAgreementLot(this, listingItemId, lotId, lotCode, rootLotId, lotQuantity, unit));
    }

    public boolean isParty(UUID participantId) {
        return sellerParticipantId.equals(participantId) || buyerParticipantId.equals(participantId);
    }

    public void cancel(String reason, Instant now) {
        this.status = AgreementStatus.CANCELLED;
        this.cancelledAt = now;
        this.cancelReason = reason;
    }

    public UUID getId() {
        return id;
    }

    public UUID getNegotiationId() {
        return negotiationId;
    }

    public UUID getListingId() {
        return listingId;
    }

    public ProductListingType getListingType() {
        return listingType;
    }

    public UUID getSellerParticipantId() {
        return sellerParticipantId;
    }

    public ParticipantCapability getSellerCapability() {
        return sellerCapability;
    }

    public UUID getBuyerParticipantId() {
        return buyerParticipantId;
    }

    public ParticipantCapability getBuyerCapability() {
        return buyerCapability;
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

    public LotUnit getUnit() {
        return unit;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public Currency getCurrency() {
        return currency;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getTerms() {
        return terms;
    }

    public AgreementStatus getStatus() {
        return status;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public List<CommercialAgreementLot> getLots() {
        return List.copyOf(lots);
    }
}
