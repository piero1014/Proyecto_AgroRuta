package site.clikplus.App_AgroRuta.marketplace.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.common.commerce.PriceMode;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.traceability.domain.EventLocation;

/**
 * Publicacion del marketplace de productos: oferta (OFFER) o demanda (PURCHASE_REQUEST).
 * Una oferta no es un lote: puede referenciar varios lotes (items), cada uno con su propia trazabilidad.
 * <p>
 * Cantidades: {@code quantity} publicada; {@code committedQuantity} comprometida en acuerdos activos;
 * disponible para negociar = quantity - committedQuantity.
 */
@Entity
@Table(name = "product_listings")
public class ProductListing {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "listing_type", nullable = false, length = 20)
    private ProductListingType listingType;

    @Column(name = "participant_id", nullable = false)
    private UUID participantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "acting_capability", nullable = false, length = 20)
    private ParticipantCapability actingCapability;

    @Column(name = "product_type", nullable = false, length = 50)
    private String productType;

    @Column(name = "variety", length = 50)
    private String variety;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(name = "committed_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal committedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private LotUnit unit;

    /** Oferta: calidad/clasificacion. Demanda: calidad solicitada. */
    @Column(name = "quality", length = 100)
    private String quality;

    /** Oferta: ubicacion de recojo. Demanda: ubicacion de entrega. */
    @Column(name = "location_description", nullable = false, length = 255)
    private String locationDescription;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "available_from")
    private LocalDate availableFrom;

    @Column(name = "required_by")
    private LocalDate requiredBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "price_mode", length = 20)
    private PriceMode priceMode;

    /** Oferta: precio unitario. Demanda: precio objetivo. */
    @Column(name = "unit_price", precision = 14, scale = 4)
    private BigDecimal unitPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "currency", length = 3)
    private Currency currency;

    /** Oferta: condiciones de entrega. Demanda: condiciones adicionales. */
    @Column(name = "terms", length = 1000)
    private String terms;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ListingStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @OneToMany(mappedBy = "listing", cascade = { CascadeType.PERSIST, CascadeType.MERGE })
    @OrderBy("itemOrder ASC")
    private List<ProductListingLot> items = new ArrayList<>();

    protected ProductListing() {
        // JPA
    }

    private ProductListing(ProductListingType type, UUID participantId, ParticipantCapability acting,
            String productType, String variety, BigDecimal quantity, LotUnit unit, String quality,
            EventLocation location, BigDecimal unitPrice, Currency currency, String terms, Instant now) {
        this.listingType = type;
        this.participantId = participantId;
        this.actingCapability = acting;
        this.productType = productType;
        this.variety = variety;
        this.quantity = quantity;
        this.committedQuantity = BigDecimal.ZERO;
        this.unit = unit;
        this.quality = quality;
        this.locationDescription = location.description();
        this.latitude = location.latitude();
        this.longitude = location.longitude();
        this.unitPrice = unitPrice;
        this.currency = currency;
        this.terms = terms;
        this.status = ListingStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static ProductListing offer(UUID sellerId, ParticipantCapability acting, String productType,
            String variety, BigDecimal quantity, LotUnit unit, String qualityGrade, EventLocation pickupLocation,
            LocalDate availableFrom, PriceMode priceMode, BigDecimal unitPrice, Currency currency,
            String deliveryTerms, Instant now) {
        ProductListing l = new ProductListing(ProductListingType.OFFER, sellerId, acting, productType, variety,
                quantity, unit, qualityGrade, pickupLocation, unitPrice, currency, deliveryTerms, now);
        l.availableFrom = availableFrom;
        l.priceMode = priceMode;
        return l;
    }

    public static ProductListing purchaseRequest(UUID buyerId, ParticipantCapability acting, String productType,
            String variety, BigDecimal requestedQuantity, LotUnit unit, String qualityRequirements,
            EventLocation deliveryLocation, LocalDate requiredAt, BigDecimal targetPrice, Currency currency,
            String terms, Instant now) {
        ProductListing l = new ProductListing(ProductListingType.PURCHASE_REQUEST, buyerId, acting, productType,
                variety, requestedQuantity, unit, qualityRequirements, deliveryLocation, targetPrice, currency,
                terms, now);
        l.requiredBy = requiredAt;
        return l;
    }

    public void addLotItem(UUID lotId, BigDecimal itemQuantity) {
        items.add(new ProductListingLot(this, items.size(), lotId, itemQuantity));
    }

    public BigDecimal remaining() {
        return quantity.subtract(committedQuantity);
    }

    public boolean isActive() {
        return status == ListingStatus.ACTIVE;
    }

    /** Compromete cantidad en un acuerdo. Si no queda cantidad pasa a FULLY_COMMITTED. */
    public void commit(BigDecimal amount, Instant now) {
        if (amount.compareTo(remaining()) > 0) {
            throw new IllegalStateException("Cantidad a comprometer supera lo disponible de la publicacion");
        }
        committedQuantity = committedQuantity.add(amount);
        if (remaining().signum() == 0 && status == ListingStatus.ACTIVE) {
            status = ListingStatus.FULLY_COMMITTED;
        }
        updatedAt = now;
    }

    /** Libera cantidad (acuerdo cancelado). Una publicacion FULLY_COMMITTED vuelve a ACTIVE; CLOSED no cambia. */
    public void release(BigDecimal amount, Instant now) {
        committedQuantity = committedQuantity.subtract(amount);
        if (status == ListingStatus.FULLY_COMMITTED && remaining().signum() > 0) {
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

    public ProductListingType getListingType() {
        return listingType;
    }

    public UUID getParticipantId() {
        return participantId;
    }

    public ParticipantCapability getActingCapability() {
        return actingCapability;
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

    public BigDecimal getCommittedQuantity() {
        return committedQuantity;
    }

    public LotUnit getUnit() {
        return unit;
    }

    public String getQuality() {
        return quality;
    }

    public EventLocation getLocation() {
        return new EventLocation(locationDescription, latitude, longitude);
    }

    public String getLocationDescription() {
        return locationDescription;
    }

    public LocalDate getAvailableFrom() {
        return availableFrom;
    }

    public LocalDate getRequiredBy() {
        return requiredBy;
    }

    public PriceMode getPriceMode() {
        return priceMode;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public Currency getCurrency() {
        return currency;
    }

    public String getTerms() {
        return terms;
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

    public List<ProductListingLot> getItems() {
        return List.copyOf(items);
    }
}
