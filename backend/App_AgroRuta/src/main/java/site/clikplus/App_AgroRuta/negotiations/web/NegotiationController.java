package site.clikplus.App_AgroRuta.negotiations.web;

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
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.logistics.service.TransportListingService;
import site.clikplus.App_AgroRuta.marketplace.service.ProductListingService;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationMarket;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationStatus;
import site.clikplus.App_AgroRuta.negotiations.service.NegotiationService;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.AcceptanceResponse;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.CounterofferRequest;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.NegotiationActionRequest;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.NegotiationResponse;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.OpenProductNegotiationRequest;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.OpenTransportNegotiationRequest;
import site.clikplus.App_AgroRuta.realtime.RealtimePublisher;

/**
 * Cotizaciones, contraofertas, aceptacion, rechazo, cancelacion e historial de negociaciones. Cada accion exitosa
 * (ya persistida) se notifica por WebSocket solo a las dos partes (ADR-046).
 */
@RestController
@RequestMapping("/api/v1")
public class NegotiationController {

    private final NegotiationService service;
    private final RealtimePublisher realtime;
    private final ProductListingService productListings;
    private final TransportListingService transportListings;

    public NegotiationController(NegotiationService service, RealtimePublisher realtime,
            ProductListingService productListings, TransportListingService transportListings) {
        this.service = service;
        this.realtime = realtime;
        this.productListings = productListings;
        this.transportListings = transportListings;
    }

    @PostMapping("/product-listings/{listingId}/negotiations")
    public ResponseEntity<NegotiationResponse> openOnProductListing(@PathVariable UUID listingId,
            @Valid @RequestBody OpenProductNegotiationRequest request) {
        NegotiationResponse n = service.openOnProductListing(listingId, request);
        realtime.negotiation("negotiation.created", n, request.participantId());
        return created(n);
    }

    @PostMapping("/transport-listings/{listingId}/negotiations")
    public ResponseEntity<NegotiationResponse> openOnTransportListing(@PathVariable UUID listingId,
            @Valid @RequestBody OpenTransportNegotiationRequest request) {
        NegotiationResponse n = service.openOnTransportListing(listingId, request);
        realtime.negotiation("negotiation.created", n, request.participantId());
        return created(n);
    }

    @GetMapping("/negotiations/{id}")
    public NegotiationResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping("/negotiations")
    public PageResponse<NegotiationResponse> search(
            @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) UUID listingId,
            @RequestParam(required = false) NegotiationStatus status,
            @RequestParam(required = false) NegotiationMarket market,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.search(participantId, listingId, status, market, page, size);
    }

    @PostMapping("/negotiations/{id}/counteroffers")
    public NegotiationResponse counteroffer(@PathVariable UUID id, @Valid @RequestBody CounterofferRequest request) {
        NegotiationResponse n = service.counteroffer(id, request);
        realtime.negotiation("negotiation.counteroffered", n, request.participantId());
        return n;
    }

    @PostMapping("/negotiations/{id}/accept")
    public AcceptanceResponse accept(@PathVariable UUID id, @Valid @RequestBody NegotiationActionRequest request) {
        AcceptanceResponse r = service.accept(id, request.participantId());
        NegotiationResponse n = r.negotiation();
        realtime.negotiation("negotiation.accepted", n, request.participantId());
        // La cantidad disponible de la publicacion cambio: se avisa al mercado con el resumen publico.
        if (n.market() == NegotiationMarket.PRODUCT) {
            realtime.productListing("market.listing.updated", productListings.summary(n.listingId()));
        } else {
            realtime.transportListing("market.listing.updated", transportListings.summary(n.listingId()));
        }
        return r;
    }

    @PostMapping("/negotiations/{id}/reject")
    public NegotiationResponse reject(@PathVariable UUID id, @Valid @RequestBody NegotiationActionRequest request) {
        NegotiationResponse n = service.reject(id, request.participantId(), request.reason());
        realtime.negotiation("negotiation.rejected", n, request.participantId());
        return n;
    }

    @PostMapping("/negotiations/{id}/cancel")
    public NegotiationResponse cancel(@PathVariable UUID id, @Valid @RequestBody NegotiationActionRequest request) {
        NegotiationResponse n = service.cancel(id, request.participantId(), request.reason());
        realtime.negotiation("negotiation.cancelled", n, request.participantId());
        return n;
    }

    private static ResponseEntity<NegotiationResponse> created(NegotiationResponse body) {
        return ResponseEntity.created(URI.create("/api/v1/negotiations/" + body.id())).body(body);
    }
}
