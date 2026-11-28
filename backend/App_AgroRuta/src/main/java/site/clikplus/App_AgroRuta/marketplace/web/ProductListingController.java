package site.clikplus.App_AgroRuta.marketplace.web;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListingType;
import site.clikplus.App_AgroRuta.marketplace.service.ProductListingService;
import site.clikplus.App_AgroRuta.marketplace.service.ProductListingService.ListingFilter;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.CreateProductOfferRequest;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.CreatePurchaseRequestRequest;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.ParticipantActionRequest;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.ProductListingSummary;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.ProductOfferResponse;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.PurchaseRequestResponse;
import site.clikplus.App_AgroRuta.realtime.RealtimePublisher;

/** Marketplace de productos: ofertas (/offers), demandas (/purchase-requests) y busqueda combinada. */
@RestController
@RequestMapping("/api/v1")
public class ProductListingController {

    private final ProductListingService service;
    private final RealtimePublisher realtime;

    public ProductListingController(ProductListingService service, RealtimePublisher realtime) {
        this.service = service;
        this.realtime = realtime;
    }

    @PostMapping("/offers")
    public ResponseEntity<ProductOfferResponse> createOffer(@Valid @RequestBody CreateProductOfferRequest request) {
        ProductOfferResponse body = service.createOffer(request);
        realtime.productListing("market.listing.created", service.summary(body.id())); // ya persistido
        return ResponseEntity.created(URI.create("/api/v1/offers/" + body.id())).body(body);
    }

    @GetMapping("/offers")
    public PageResponse<ProductOfferResponse> listOffers(
            @RequestParam(required = false) String productType,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) ListingStatus status,
            @RequestParam(required = false) UUID participantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listOffers(new ListingFilter(null, productType, location, status, participantId), page, size);
    }

    @GetMapping("/offers/{id}")
    public ProductOfferResponse getOffer(@PathVariable UUID id) {
        return service.getOffer(id);
    }

    @PostMapping("/purchase-requests")
    public ResponseEntity<PurchaseRequestResponse> createPurchaseRequest(
            @Valid @RequestBody CreatePurchaseRequestRequest request) {
        PurchaseRequestResponse body = service.createPurchaseRequest(request);
        realtime.productListing("market.listing.created", service.summary(body.id()));
        return ResponseEntity.created(URI.create("/api/v1/purchase-requests/" + body.id())).body(body);
    }

    @GetMapping("/purchase-requests")
    public PageResponse<PurchaseRequestResponse> listPurchaseRequests(
            @RequestParam(required = false) String productType,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) ListingStatus status,
            @RequestParam(required = false) UUID participantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listPurchaseRequests(new ListingFilter(null, productType, location, status, participantId),
                page, size);
    }

    @GetMapping("/purchase-requests/{id}")
    public PurchaseRequestResponse getPurchaseRequest(@PathVariable UUID id) {
        return service.getPurchaseRequest(id);
    }

    /** Busqueda combinada por tipo de publicacion, producto, ubicacion, estado y participante. */
    @GetMapping("/product-listings")
    public PageResponse<ProductListingSummary> search(
            @RequestParam(required = false) ProductListingType listingType,
            @RequestParam(required = false) String productType,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) ListingStatus status,
            @RequestParam(required = false) UUID participantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.searchAll(new ListingFilter(listingType, productType, location, status, participantId), page,
                size);
    }

    @PostMapping("/product-listings/{id}/close")
    public ProductListingSummary close(@PathVariable UUID id, @Valid @RequestBody ParticipantActionRequest request) {
        ProductListingSummary closed = service.close(id, request.participantId(), request.reason());
        realtime.productListing("market.listing.closed", closed);
        return closed;
    }
}
