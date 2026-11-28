package site.clikplus.App_AgroRuta.logistics.web;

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
import site.clikplus.App_AgroRuta.realtime.RealtimePublisher;
import site.clikplus.App_AgroRuta.common.commerce.AgreementStatus;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.logistics.domain.TransportListingType;
import site.clikplus.App_AgroRuta.logistics.service.LogisticsAgreementService;
import site.clikplus.App_AgroRuta.logistics.service.TransportListingService;
import site.clikplus.App_AgroRuta.logistics.service.TransportListingService.TransportFilter;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.CreateTransportOfferRequest;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.CreateTransportRequestRequest;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.LogisticsAgreementResponse;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.TransportListingSummary;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.TransportOfferResponse;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.TransportRequestResponse;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.ParticipantActionRequest;

/** Marketplace de transporte y acuerdos logisticos. Sin GPS ni seguimiento (Sprint 4). */
@RestController
@RequestMapping("/api/v1")
public class TransportListingController {

    private final TransportListingService service;
    private final LogisticsAgreementService agreementService;
    private final RealtimePublisher realtime;

    public TransportListingController(TransportListingService service, LogisticsAgreementService agreementService,
            RealtimePublisher realtime) {
        this.service = service;
        this.agreementService = agreementService;
        this.realtime = realtime;
    }

    @PostMapping("/transport-offers")
    public ResponseEntity<TransportOfferResponse> createOffer(@Valid @RequestBody CreateTransportOfferRequest request) {
        TransportOfferResponse body = service.createOffer(request);
        realtime.transportListing("market.listing.created", service.summary(body.id()));
        return ResponseEntity.created(URI.create("/api/v1/transport-offers/" + body.id())).body(body);
    }

    @GetMapping("/transport-offers/{id}")
    public TransportOfferResponse getOffer(@PathVariable UUID id) {
        return service.getOffer(id);
    }

    @PostMapping("/transport-requests")
    public ResponseEntity<TransportRequestResponse> createRequest(
            @Valid @RequestBody CreateTransportRequestRequest request) {
        TransportRequestResponse body = service.createRequest(request);
        realtime.transportListing("market.listing.created", service.summary(body.id()));
        return ResponseEntity.created(URI.create("/api/v1/transport-requests/" + body.id())).body(body);
    }

    @GetMapping("/transport-requests/{id}")
    public TransportRequestResponse getRequest(@PathVariable UUID id) {
        return service.getRequest(id);
    }

    @GetMapping("/transport-listings")
    public PageResponse<TransportListingSummary> search(
            @RequestParam(required = false) TransportListingType listingType,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) ListingStatus status,
            @RequestParam(required = false) Boolean refrigeration,
            @RequestParam(required = false) UUID participantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.search(new TransportFilter(listingType, location, status, refrigeration, participantId), page,
                size);
    }

    @PostMapping("/transport-listings/{id}/close")
    public TransportListingSummary close(@PathVariable UUID id, @Valid @RequestBody ParticipantActionRequest request) {
        TransportListingSummary closed = service.close(id, request.participantId(), request.reason());
        realtime.transportListing("market.listing.closed", closed);
        return closed;
    }

    @GetMapping("/logistics-agreements/{id}")
    public LogisticsAgreementResponse getAgreement(@PathVariable UUID id) {
        return agreementService.get(id);
    }

    @GetMapping("/logistics-agreements")
    public PageResponse<LogisticsAgreementResponse> searchAgreements(
            @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) UUID relatedCommercialAgreementId,
            @RequestParam(required = false) AgreementStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return agreementService.search(participantId, relatedCommercialAgreementId, status, page, size);
    }

    @PostMapping("/logistics-agreements/{id}/cancel")
    public LogisticsAgreementResponse cancelAgreement(@PathVariable UUID id,
            @Valid @RequestBody ParticipantActionRequest request) {
        return agreementService.cancel(id, request.participantId(), request.reason());
    }
}
