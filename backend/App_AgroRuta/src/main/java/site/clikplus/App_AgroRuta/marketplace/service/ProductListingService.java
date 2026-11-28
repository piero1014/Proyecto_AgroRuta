package site.clikplus.App_AgroRuta.marketplace.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import site.clikplus.App_AgroRuta.common.commerce.BusinessCalendar;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.common.commerce.PriceMode;
import site.clikplus.App_AgroRuta.common.error.ApiError;
import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.domain.TraceabilityStatus;
import site.clikplus.App_AgroRuta.lots.repository.ProductLotRepository;
import site.clikplus.App_AgroRuta.lots.service.LotService;
import site.clikplus.App_AgroRuta.lots.service.LotSubdivisionService;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationResponse;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListing;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListingLot;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListingType;
import site.clikplus.App_AgroRuta.marketplace.repository.ProductListingRepository;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.CreateProductOfferRequest;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.CreatePurchaseRequestRequest;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.OfferItemRequest;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.OfferItemResponse;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.ProductListingSummary;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.ProductOfferResponse;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.PurchaseRequestResponse;
import site.clikplus.App_AgroRuta.negotiations.domain.Negotiation;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationStatus;
import site.clikplus.App_AgroRuta.negotiations.repository.NegotiationRepository;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.service.ParticipantService;

/** Publicacion, consulta y cierre de ofertas y demandas de productos. */
@Service
public class ProductListingService {

    public static final String NOT_FOUND_CODE = "LISTING_NOT_FOUND";
    public static final String NOT_ACTIVE_CODE = "LISTING_NOT_ACTIVE";
    public static final String NOT_OWNER_CODE = "NOT_LISTING_OWNER";

    private final ProductListingRepository repository;
    private final ProductLotRepository lotRepository;
    private final NegotiationRepository negotiationRepository;
    private final ParticipantService participantService;
    private final Clock clock;

    public ProductListingService(ProductListingRepository repository, ProductLotRepository lotRepository,
            NegotiationRepository negotiationRepository, ParticipantService participantService, Clock clock) {
        this.repository = repository;
        this.lotRepository = lotRepository;
        this.negotiationRepository = negotiationRepository;
        this.participantService = participantService;
        this.clock = clock;
    }

    /** Filtros de busqueda; todos opcionales. {@code location} busca por subcadena (sin distinguir mayusculas). */
    public record ListingFilter(ProductListingType listingType, String productType, String location,
            ListingStatus status, UUID participantId) {
    }

    // ------------------------------------------------------------------ alta

    @Transactional
    public ProductOfferResponse createOffer(CreateProductOfferRequest r) {
        participantService.requireActing(r.sellerParticipantId(), r.actingCapability(),
                ParticipantCapability.PRODUCT_SELLER_SIDE, "sellerParticipantId");
        ValidationErrors errors = new ValidationErrors();
        validatePrice(r.priceMode(), r.unitPrice(), r.currency() != null, errors);
        if (r.pickupLocation().hasIncompleteCoordinates()) {
            errors.add("pickupLocation", "latitude y longitude deben enviarse juntas");
        }
        List<OfferItemRequest> items = r.items() == null ? List.of() : r.items();
        Set<UUID> seen = new HashSet<>();
        BigDecimal itemsTotal = BigDecimal.ZERO;
        for (int i = 0; i < items.size(); i++) {
            OfferItemRequest item = items.get(i);
            if (!seen.add(item.lotId())) {
                errors.add("items[" + i + "].lotId", "lote repetido en la oferta");
            }
            if (item.unit() != r.unit()) {
                errors.add("items[" + i + "].unit", "debe ser " + r.unit() + " (unidad de la oferta)");
            }
            itemsTotal = itemsTotal.add(item.quantity());
        }
        if (!items.isEmpty() && itemsTotal.compareTo(r.quantity()) != 0) {
            errors.add("quantity", "debe ser igual a la suma de las cantidades de items ("
                    + Quantities.normalize(itemsTotal).toPlainString() + ")");
        }
        errors.throwIfAny();

        // Validacion contra los lotes: existen, mismo producto/unidad, activos y con disponible suficiente.
        List<ApiError.FieldErrorDetail> shortages = new ArrayList<>();
        ValidationErrors lotErrors = new ValidationErrors();
        for (int i = 0; i < items.size(); i++) {
            OfferItemRequest item = items.get(i);
            ProductLot lot = lotRepository.findById(item.lotId()).orElseThrow(
                    () -> new ResourceNotFoundException(LotService.NOT_FOUND_CODE, "Lote no encontrado (items)"));
            if (!lot.getProductType().equals(r.productType())) {
                lotErrors.add("items[" + i + "].lotId", "el lote " + lot.getCode() + " es de " + lot.getProductType());
            }
            if (lot.getUnit() != r.unit()) {
                lotErrors.add("items[" + i + "].unit", "el lote " + lot.getCode() + " se mide en " + lot.getUnit());
            }
            if (lot.getTraceabilityStatus() != TraceabilityStatus.ACTIVE) {
                lotErrors.add("items[" + i + "].lotId", "el lote " + lot.getCode() + " no esta activo");
            }
            if (item.quantity().compareTo(lot.getAvailableQuantity()) > 0) {
                shortages.add(new ApiError.FieldErrorDetail("items[" + i + "].quantity",
                        "lote " + lot.getCode() + ": disponible "
                                + Quantities.normalize(lot.getAvailableQuantity()).toPlainString() + " " + lot.getUnit()));
            }
        }
        lotErrors.throwIfAny();
        if (!shortages.isEmpty()) {
            throw new BusinessConflictException(LotSubdivisionService.INSUFFICIENT_QUANTITY_CODE,
                    "La cantidad ofrecida supera el disponible de los lotes", shortages);
        }

        ProductListing listing = ProductListing.offer(r.sellerParticipantId(), r.actingCapability(), r.productType(),
                r.variety(), r.quantity(), r.unit(), trim(r.qualityGrade()), r.pickupLocation().toEventLocation(),
                r.availableFrom(), r.priceMode(), r.unitPrice(), r.currency(), trim(r.deliveryTerms()),
                Instant.now(clock));
        items.forEach(item -> listing.addLotItem(item.lotId(), item.quantity()));
        return toOffer(repository.save(listing));
    }

    @Transactional
    public PurchaseRequestResponse createPurchaseRequest(CreatePurchaseRequestRequest r) {
        participantService.requireActing(r.buyerParticipantId(), r.actingCapability(),
                ParticipantCapability.PRODUCT_BUYER_SIDE, "buyerParticipantId");
        ValidationErrors errors = new ValidationErrors();
        if (r.targetPrice() != null && r.currency() == null) {
            errors.add("currency", "obligatoria cuando se indica targetPrice");
        }
        if (r.requiredAt().isBefore(BusinessCalendar.today(clock))) {
            errors.add("requiredAt", "no puede ser una fecha pasada");
        }
        if (r.deliveryLocation().hasIncompleteCoordinates()) {
            errors.add("deliveryLocation", "latitude y longitude deben enviarse juntas");
        }
        errors.throwIfAny();
        ProductListing listing = ProductListing.purchaseRequest(r.buyerParticipantId(), r.actingCapability(),
                r.productType(), r.variety(), r.requestedQuantity(), r.unit(), trim(r.qualityRequirements()),
                r.deliveryLocation().toEventLocation(), r.requiredAt(), r.targetPrice(), r.currency(), trim(r.terms()),
                Instant.now(clock));
        return toPurchaseRequest(repository.save(listing));
    }

    // ------------------------------------------------------------------ consulta

    @Transactional(readOnly = true)
    public ProductOfferResponse getOffer(UUID id) {
        return toOffer(find(id, ProductListingType.OFFER));
    }

    @Transactional(readOnly = true)
    public PurchaseRequestResponse getPurchaseRequest(UUID id) {
        return toPurchaseRequest(find(id, ProductListingType.PURCHASE_REQUEST));
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductOfferResponse> listOffers(ListingFilter f, int page, int size) {
        Page<ProductListing> result = search(withType(f, ProductListingType.OFFER), page, size);
        return PageResponse.from(result, this::toOffer);
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseRequestResponse> listPurchaseRequests(ListingFilter f, int page, int size) {
        Page<ProductListing> result = search(withType(f, ProductListingType.PURCHASE_REQUEST), page, size);
        return PageResponse.from(result, ProductListingService::toPurchaseRequest);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductListingSummary> searchAll(ListingFilter f, int page, int size) {
        return PageResponse.from(search(f, page, size), ProductListingService::toSummary);
    }

    /** Resumen publico de una publicacion (mapa y notificaciones del mercado, Sprint 7). */
    @Transactional(readOnly = true)
    public ProductListingSummary summary(UUID id) {
        return toSummary(repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Publicacion no encontrada")));
    }

    // ------------------------------------------------------------------ cierre

    /**
     * Cierra la publicacion (solo quien publico). Las negociaciones abiertas se cancelan; los acuerdos ya
     * celebrados se mantienen con su cantidad comprometida.
     */
    @Transactional
    public ProductListingSummary close(UUID id, UUID participantId, String reason) {
        ProductListing listing = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Publicacion no encontrada"));
        if (!listing.getParticipantId().equals(participantId)) {
            throw new ForbiddenOperationException(NOT_OWNER_CODE, "Solo quien publico puede cerrar la publicacion");
        }
        if (listing.getStatus() == ListingStatus.CLOSED) {
            throw new BusinessConflictException(NOT_ACTIVE_CODE, "La publicacion ya esta cerrada", List.of());
        }
        Instant now = Instant.now(clock);
        listing.close(now);
        String why = "Publicacion cerrada" + (reason == null || reason.isBlank() ? "" : ": " + reason.trim());
        for (Negotiation n : negotiationRepository.findByProductListingIdAndStatusIn(id,
                EnumSet.of(NegotiationStatus.PENDING, NegotiationStatus.COUNTEROFFERED))) {
            n.cancel(why, now);
        }
        return toSummary(listing);
    }

    // ------------------------------------------------------------------ utilidades

    private ProductListing find(UUID id, ProductListingType type) {
        return repository.findById(id).filter(l -> l.getListingType() == type)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Publicacion no encontrada"));
    }

    private Page<ProductListing> search(ListingFilter f, int page, int size) {
        Specification<ProductListing> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (f.listingType() != null) {
                p.add(cb.equal(root.get("listingType"), f.listingType()));
            }
            if (f.productType() != null && !f.productType().isBlank()) {
                p.add(cb.equal(root.get("productType"), f.productType().trim().toUpperCase()));
            }
            if (f.location() != null && !f.location().isBlank()) {
                p.add(cb.like(cb.lower(root.get("locationDescription")),
                        "%" + f.location().trim().toLowerCase() + "%"));
            }
            if (f.status() != null) {
                p.add(cb.equal(root.get("status"), f.status()));
            }
            if (f.participantId() != null) {
                p.add(cb.equal(root.get("participantId"), f.participantId()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return repository.findAll(spec, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    private static ListingFilter withType(ListingFilter f, ProductListingType type) {
        return new ListingFilter(type, f.productType(), f.location(), f.status(), f.participantId());
    }

    static void validatePrice(PriceMode mode, BigDecimal unitPrice, boolean hasCurrency, ValidationErrors errors) {
        if (mode == PriceMode.FIXED && unitPrice == null) {
            errors.add("unitPrice", "obligatorio con priceMode FIXED");
        }
        if (mode == PriceMode.QUOTE_REQUESTED && unitPrice != null) {
            errors.add("unitPrice", "no se indica con priceMode QUOTE_REQUESTED");
        }
        if (unitPrice != null && !hasCurrency) {
            errors.add("currency", "obligatoria cuando se indica un precio");
        }
    }

    ProductOfferResponse toOffer(ProductListing l) {
        List<ProductListingLot> items = l.getItems();
        Map<UUID, ProductLot> lots = lotRepository.findAllById(items.stream().map(ProductListingLot::getLotId).toList())
                .stream().collect(Collectors.toMap(ProductLot::getId, Function.identity()));
        List<OfferItemResponse> itemResponses = items.stream().map(i -> {
            ProductLot lot = lots.get(i.getLotId());
            return new OfferItemResponse(i.getLotId(), lot == null ? null : lot.getCode(),
                    lot == null ? null : lot.getRootLotId(), Quantities.normalize(i.getQuantity()),
                    Quantities.normalize(i.getCommittedQuantity()), l.getUnit());
        }).toList();
        return new ProductOfferResponse(l.getId(), l.getListingType(), l.getParticipantId(), l.getActingCapability(),
                l.getProductType(), l.getVariety(), Quantities.normalize(l.getQuantity()),
                Quantities.normalize(l.getCommittedQuantity()), Quantities.normalize(l.remaining()), l.getUnit(),
                l.getQuality(), itemResponses, l.getPriceMode(), l.getUnitPrice(), l.getCurrency(), location(l),
                l.getAvailableFrom(), l.getTerms(), l.getStatus(), l.getCreatedAt(), l.getUpdatedAt(), l.getClosedAt());
    }

    static PurchaseRequestResponse toPurchaseRequest(ProductListing l) {
        return new PurchaseRequestResponse(l.getId(), l.getListingType(), l.getParticipantId(),
                l.getActingCapability(), l.getProductType(), l.getVariety(), Quantities.normalize(l.getQuantity()),
                Quantities.normalize(l.getCommittedQuantity()), Quantities.normalize(l.remaining()), l.getUnit(),
                l.getQuality(), location(l), l.getRequiredBy(), l.getUnitPrice(), l.getCurrency(), l.getTerms(),
                l.getStatus(), l.getCreatedAt(), l.getUpdatedAt(), l.getClosedAt());
    }

    static ProductListingSummary toSummary(ProductListing l) {
        return new ProductListingSummary(l.getId(), l.getListingType(), l.getParticipantId(), l.getActingCapability(),
                l.getProductType(), l.getVariety(), Quantities.normalize(l.getQuantity()),
                Quantities.normalize(l.remaining()), l.getUnit(), l.getQuality(), l.getLocationDescription(),
                l.getAvailableFrom(), l.getRequiredBy(), l.getPriceMode(), l.getUnitPrice(), l.getCurrency(),
                l.getItems().size(), l.getStatus(), l.getCreatedAt(), l.getLocation().latitude(),
                l.getLocation().longitude());
    }

    private static LocationResponse location(ProductListing l) {
        return new LocationResponse(l.getLocation().description(), l.getLocation().latitude(),
                l.getLocation().longitude());
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
