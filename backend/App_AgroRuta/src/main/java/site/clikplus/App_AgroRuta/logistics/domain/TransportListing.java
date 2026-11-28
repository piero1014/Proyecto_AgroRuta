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
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.common.commerce.PriceMode;
import site.clikplus.App_AgroRuta.common.commerce.PricingBasis;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.traceability.domain.EventLocation;

/**
 * Publicacion del marketplace de transporte. Solo publicacion y negociacion: la ejecucion, el GPS y el
 * seguimiento corresponden al Sprint 4.
 * <ul>
 * <li>TRANSPORT_OFFER: {@code quantity}/{@code unit} = capacidad; origen = zona de operacion. Una oferta puede
 * originar varios acuerdos (no se descuenta capacidad: la disponibilidad es temporal, no un stock).</li>
 * <li>TRANSPORT_REQUEST: {@code quantity}/{@code unit} = carga; origen = recojo; destino obligatorio. Al
 * aceptarse un servicio pasa a FULLY_COMMITTED (atendida).</li>
 * </ul>
 */
@Entity
@Table(name = "transport_listings")
public class TransportListing {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "listing_type", nullable = false, length = 20)
    private TransportListingType listingType;

    @Column(name = "participant_id", nullable = false)
    private UUID participantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "acting_capability", nullable = false, length = 20)
    private ParticipantCapability actingCapability;

    @Column(name = "vehicle_type", length = 50)
    private String vehicleType;

    @Column(name = "cargo_description", length = 200)
    private String cargoDescription;

    @Column(name = "product_type", length = 50)
    private String productType;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private LotUnit unit;

    @Column(name = "origin_description", nullable = false, length = 255)
    private String originDescription;

    @Column(name = "origin_latitude")
    private Double originLatitude;

    @Column(name = "origin_longitude")
    private Double originLongitude;

    @Column(name = "destination_description", length = 255)
    private String destinationDescription;

    @Column(name = "destination_latitude")
    private Double destinationLatitude;

    @Column(name = "destination_longitude")
    private Double destinationLongitude;

    @Column(name = "routes_description", length = 500)
    private String routesDescription;

    @Column(name = "available_from")
    private LocalDate availableFrom;

    @Column(name = "available_until")
    private LocalDate availableUntil;

    @Column(name = "required_date")
    private LocalDate requiredDate;

    /** Oferta: el vehiculo tiene refrigeracion. Solicitud: se requiere refrigeracion. */
    @Column(name = "refrigeration", nullable = false)
    private boolean refrigeration;

    @Enumerated(EnumType.STRING)
    @Column(name = "price_mode", length = 20)
    private PriceMode priceMode;

    /** Oferta: tarifa. Solicitud: precio objetivo. */
    @Column(name = "unit_price", precision = 14, scale = 4)
    private BigDecimal unitPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_basis", length = 20)
    private PricingBasis pricingBasis;

    @Enumerated(EnumType.STRING)
    @Column(name = "currency", length = 3)
    private Currency currency;

    /** Oferta: condiciones. Solicitud: requisitos especiales. */
    @Column(name = "terms", length = 1000)
    private String terms;

    @Column(name = "related_commercial_agreement_id")
    private UUID relatedCommercialAgreementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ListingStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected TransportListing() {
        // JPA
    }

    public static TransportListing offer(UUID carrierId, String vehicleType, BigDecimal capacity, LotUnit unit,
            EventLocation operatingZone, String routesDescription, LocalDate availableFrom, LocalDate availableUntil,
            boolean refrigerated, PriceMode priceMode, BigDecimal rate, PricingBasis basis, Currency currency,
            String terms, Instant now) {
        TransportListing l = base(TransportListingType.TRANSPORT_OFFER, carrierId, ParticipantCapability.CARRIER,
                capacity, unit, operatingZone, refrigerated, rate, basis, currency, terms, now);
        l.vehicleType = vehicleType;
        l.routesDescription = routesDescription;
        l.availableFrom = availableFrom;
        l.availableUntil = availableUntil;
        l.priceMode = priceMode;
        return l;
    }

    public static TransportListing request(UUID requesterId, ParticipantCapability acting, String cargoDescription,
            String productType, BigDecimal quantity, LotUnit unit, EventLocation pickup, EventLocation delivery,
            LocalDate requiredDate, boolean refrigerationRequired, BigDecimal targetPrice, PricingBasis basis,
            Currency currency, String specialRequirements, UUID relatedCommercialAgreementId, Instant now) {
        TransportListing l = base(TransportListingType.TRANSPORT_REQUEST, requesterId, acting, quantity, unit, pickup,
                refrigerationRequired, targetPrice, basis, currency, specialRequirements, now);
        l.cargoDescription = cargoDescription;
        l.productType = productType;
        l.destinationDescription = delivery.description();
        l.destinationLatitude = delivery.latitude();
        l.destinationLongitude = delivery.longitude();
        l.requiredDate = requiredDate;
        l.relatedCommercialAgreementId = relatedCommercialAgreementId;
        return l;
    }

    private static TransportListing base(TransportListingType type, UUID participantId, ParticipantCapability acting,
            BigDecimal quantity, LotUnit unit, EventLocation origin, boolean refrigeration, BigDecimal price,
            PricingBasis basis, Currency currency, String terms, Instant now) {
        TransportListing l = new TransportListing();
        l.listingType = type;
        l.participantId = participantId;
        l.actingCapability = acting;
        l.quantity = quantity;
        l.unit = unit;
        l.originDescription = origin.description();
        l.originLatitude = origin.latitude();
        l.originLongitude = origin.longitude();
        l.refrigeration = refrigeration;
        l.unitPrice = price;
        l.pricingBasis = basis;
        l.currency = currency;
        l.terms = terms;
        l.status = ListingStatus.ACTIVE;
        l.createdAt = now;
        l.updatedAt = now;
        return l;
    }

    public boolean isActive() {
        return status == ListingStatus.ACTIVE;
    }

    /** Solicitud atendida por un acuerdo logistico. */
    public void markFulfilled(Instant now) {
        if (listingType == TransportListingType.TRANSPORT_REQUEST && status == ListingStatus.ACTIVE) {
            status = ListingStatus.FULLY_COMMITTED;
        }
        updatedAt = now;
    }

    /** Acuerdo logistico cancelado: una solicitud atendida vuelve a ACTIVE (CLOSED no cambia). */
    public void reopenIfFulfilled(Instant now) {
        if (status == ListingStatus.FULLY_COMMITTED) {
            status = ListingStatus.ACTIVE;
        }
        updatedAt = now;
    }

    public void close(Instant now) {
        status = ListingStatus.CLOSED;
        closedAt = now;
        updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public TransportListingType getListingType() {
        return listingType;
    }

    public UUID getParticipantId() {
        return participantId;
    }

    public ParticipantCapability getActingCapability() {
        return actingCapability;
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public String getCargoDescription() {
        return cargoDescription;
    }

    public String getProductType() {
        return productType;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public LotUnit getUnit() {
        return unit;
    }

    public EventLocation getOrigin() {
        return new EventLocation(originDescription, originLatitude, originLongitude);
    }

    public EventLocation getDestination() {
        return destinationDescription == null ? null
                : new EventLocation(destinationDescription, destinationLatitude, destinationLongitude);
    }

    public String getRoutesDescription() {
        return routesDescription;
    }

    public LocalDate getAvailableFrom() {
        return availableFrom;
    }

    public LocalDate getAvailableUntil() {
        return availableUntil;
    }

    public LocalDate getRequiredDate() {
        return requiredDate;
    }

    public boolean isRefrigeration() {
        return refrigeration;
    }

    public PriceMode getPriceMode() {
        return priceMode;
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

    public String getTerms() {
        return terms;
    }

    public UUID getRelatedCommercialAgreementId() {
        return relatedCommercialAgreementId;
    }

    public ListingStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
