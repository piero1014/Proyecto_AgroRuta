package site.clikplus.App_AgroRuta.negotiations.domain;

import java.math.BigDecimal;
import java.time.Instant;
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
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.commerce.PricingBasis;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;

/** Propuesta (cotizacion o contraoferta). Inmutable: el historial nunca se sobrescribe. */
@Entity
@Table(name = "negotiation_proposals")
public class NegotiationProposal {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negotiation_id", nullable = false)
    private Negotiation negotiation;

    @Column(name = "sequence_number", nullable = false)
    private int sequenceNumber;

    @Column(name = "proposed_by_participant_id", nullable = false)
    private UUID proposedByParticipantId;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private LotUnit unit;

    @Column(name = "unit_price", nullable = false, precision = 14, scale = 4)
    private BigDecimal unitPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_basis", nullable = false, length = 20)
    private PricingBasis pricingBasis;

    @Enumerated(EnumType.STRING)
    @Column(name = "currency", nullable = false, length = 3)
    private Currency currency;

    @Column(name = "total_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "message", length = 1000)
    private String message;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected NegotiationProposal() {
        // JPA
    }

    NegotiationProposal(Negotiation negotiation, int sequenceNumber, ProposalTerms terms, Instant createdAt) {
        this.negotiation = negotiation;
        this.sequenceNumber = sequenceNumber;
        this.proposedByParticipantId = terms.proposedBy();
        this.quantity = terms.quantity();
        this.unit = terms.unit();
        this.unitPrice = terms.unitPrice();
        this.pricingBasis = terms.pricingBasis();
        this.currency = terms.currency();
        this.totalAmount = terms.pricingBasis().total(terms.quantity(), terms.unitPrice());
        this.message = terms.message();
        this.expiresAt = terms.expiresAt();
        this.createdAt = createdAt;
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && now.isAfter(expiresAt);
    }

    public UUID getId() {
        return id;
    }

    public int getSequenceNumber() {
        return sequenceNumber;
    }

    public UUID getProposedByParticipantId() {
        return proposedByParticipantId;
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

    public PricingBasis getPricingBasis() {
        return pricingBasis;
    }

    public Currency getCurrency() {
        return currency;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getMessage() {
        return message;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
