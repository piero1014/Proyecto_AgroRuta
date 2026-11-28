package site.clikplus.App_AgroRuta.logistics.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import site.clikplus.App_AgroRuta.common.commerce.AgreementStatus;
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.commerce.PricingBasis;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;

/**
 * Acuerdo de servicio de transporte. Distinto del acuerdo comercial: el transportista NO adquiere la
 * propiedad de la mercancia. Puede vincularse opcionalmente a un acuerdo comercial.
 */
@Entity
@Table(name = "logistics_agreements")
public class LogisticsAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "negotiation_id", nullable = false, unique = true)
    private UUID negotiationId;

    @Column(name = "transport_listing_id", nullable = false)
    private UUID transportListingId;

    @Enumerated(EnumType.STRING)
    @Column(name = "listing_type", nullable = false, length = 20)
    private TransportListingType listingType;

    @Column(name = "carrier_participant_id", nullable = false)
    private UUID carrierParticipantId;

    @Column(name = "shipper_participant_id", nullable = false)
    private UUID shipperParticipantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "shipper_capability", nullable = false, length = 20)
    private ParticipantCapability shipperCapability;

    @Column(name = "cargo_description", nullable = false, length = 200)
    private String cargoDescription;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private LotUnit unit;

    @Column(name = "pickup_location_description", nullable = false, length = 255)
    private String pickupLocationDescription;

    @Column(name = "delivery_location_description", nullable = false, length = 255)
    private String deliveryLocationDescription;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    @Column(name = "refrigeration_required", nullable = false)
    private boolean refrigerationRequired;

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

    @Column(name = "terms", length = 1000)
    private String terms;

    @Column(name = "related_commercial_agreement_id")
    private UUID relatedCommercialAgreementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AgreementStatus status;

    @Column(name = "accepted_at", nullable = false)
    private Instant acceptedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    protected LogisticsAgreement() {
        // JPA
    }

    public LogisticsAgreement(UUID negotiationId, TransportListing listing, UUID carrierId, UUID shipperId,
            ParticipantCapability shipperCapability, String cargoDescription, BigDecimal quantity, LotUnit unit,
            String pickup, String delivery, LocalDate serviceDate, boolean refrigerationRequired,
            BigDecimal unitPrice, PricingBasis basis, Currency currency, BigDecimal totalAmount, String terms,
            UUID relatedCommercialAgreementId, Instant acceptedAt) {
        this.negotiationId = negotiationId;
        this.transportListingId = listing.getId();
        this.listingType = listing.getListingType();
        this.carrierParticipantId = carrierId;
        this.shipperParticipantId = shipperId;
        this.shipperCapability = shipperCapability;
        this.cargoDescription = cargoDescription;
        this.quantity = quantity;
        this.unit = unit;
        this.pickupLocationDescription = pickup;
        this.deliveryLocationDescription = delivery;
        this.serviceDate = serviceDate;
        this.refrigerationRequired = refrigerationRequired;
        this.unitPrice = unitPrice;
        this.pricingBasis = basis;
        this.currency = currency;
        this.totalAmount = totalAmount;
        this.terms = terms;
        this.relatedCommercialAgreementId = relatedCommercialAgreementId;
        this.status = AgreementStatus.ACTIVE;
        this.acceptedAt = acceptedAt;
    }

    public boolean isParty(UUID participantId) {
        return carrierParticipantId.equals(participantId) || shipperParticipantId.equals(participantId);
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

    public UUID getTransportListingId() {
        return transportListingId;
    }

    public TransportListingType getListingType() {
        return listingType;
    }

    public UUID getCarrierParticipantId() {
        return carrierParticipantId;
    }

    public UUID getShipperParticipantId() {
        return shipperParticipantId;
    }

    public ParticipantCapability getShipperCapability() {
        return shipperCapability;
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

    public String getPickupLocationDescription() {
        return pickupLocationDescription;
    }

    public String getDeliveryLocationDescription() {
        return deliveryLocationDescription;
    }

    public LocalDate getServiceDate() {
        return serviceDate;
    }

    public boolean isRefrigerationRequired() {
        return refrigerationRequired;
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

    public String getTerms() {
        return terms;
    }

    public UUID getRelatedCommercialAgreementId() {
        return relatedCommercialAgreementId;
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
}
