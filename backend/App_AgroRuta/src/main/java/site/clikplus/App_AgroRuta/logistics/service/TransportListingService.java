package site.clikplus.App_AgroRuta.logistics.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import site.clikplus.App_AgroRuta.common.commerce.BusinessCalendar;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.common.commerce.PriceMode;
import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.logistics.domain.TransportListing;
import site.clikplus.App_AgroRuta.logistics.domain.TransportListingType;
import site.clikplus.App_AgroRuta.logistics.repository.TransportListingRepository;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.CreateTransportOfferRequest;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.CreateTransportRequestRequest;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.TransportListingSummary;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.TransportOfferResponse;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.TransportRequestResponse;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationResponse;
import site.clikplus.App_AgroRuta.marketplace.domain.CommercialAgreement;
import site.clikplus.App_AgroRuta.marketplace.repository.CommercialAgreementRepository;
import site.clikplus.App_AgroRuta.marketplace.service.CommercialAgreementService;
import site.clikplus.App_AgroRuta.marketplace.service.ProductListingService;
import site.clikplus.App_AgroRuta.negotiations.domain.Negotiation;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationStatus;
import site.clikplus.App_AgroRuta.negotiations.repository.NegotiationRepository;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.service.ParticipantService;
import site.clikplus.App_AgroRuta.traceability.domain.EventLocation;

/** Publicacion, consulta y cierre de ofertas y solicitudes de transporte. Sin GPS ni seguimiento (Sprint 4). */
@Service
public class TransportListingService {

    private final TransportListingRepository repository;
    private final CommercialAgreementRepository commercialAgreementRepository;
    private final NegotiationRepository negotiationRepository;
    private final ParticipantService participantService;
    private final Clock clock;

    public TransportListingService(TransportListingRepository repository,
            CommercialAgreementRepository commercialAgreementRepository, NegotiationRepository negotiationRepository,
            ParticipantService participantService, Clock clock) {
        this.repository = repository;
        this.commercialAgreementRepository = commercialAgreementRepository;
        this.negotiationRepository = negotiationRepository;
        this.participantService = participantService;
        this.clock = clock;
    }

    public record TransportFilter(TransportListingType listingType, String location, ListingStatus status,
            Boolean refrigeration, UUID participantId) {
    }

    @Transactional
    public TransportOfferResponse createOffer(CreateTransportOfferRequest r) {
        participantService.requireActing(r.carrierParticipantId(), ParticipantCapability.CARRIER,
                ParticipantCapability.CARRIER_SIDE, "carrierParticipantId");
        ValidationErrors errors = new ValidationErrors();
        validateRate(r.priceMode(), r.rate(), r.pricingBasis(), r.currency(), "rate", errors);
        if (r.availableUntil() != null) {
            if (r.availableUntil().isBefore(r.availableFrom())) {
                errors.add("availableUntil", "no puede ser anterior a availableFrom");
            }
            if (r.availableUntil().isBefore(BusinessCalendar.today(clock))) {
                errors.add("availableUntil", "no puede ser una fecha pasada");
            }
        }
        if (r.operatingZone().hasIncompleteCoordinates()) {
            errors.add("operatingZone", "latitude y longitude deben enviarse juntas");
        }
        errors.throwIfAny();
        TransportListing listing = TransportListing.offer(r.carrierParticipantId(), r.vehicleType(),
                r.capacityQuantity(), r.capacityUnit(), r.operatingZone().toEventLocation(), trim(r.routesDescription()),
                r.availableFrom(), r.availableUntil(), r.refrigerated(), r.priceMode(), r.rate(), r.pricingBasis(),
                r.currency(), trim(r.terms()), Instant.now(clock));
        return toOffer(repository.save(listing));
    }

    @Transactional
    public TransportRequestResponse createRequest(CreateTransportRequestRequest r) {
        participantService.requireActing(r.requesterParticipantId(), r.actingCapability(), ParticipantCapability.ANY,
                "requesterParticipantId");
        ValidationErrors errors = new ValidationErrors();
        if (r.targetPrice() != null) {
            if (r.currency() == null) {
                errors.add("currency", "obligatoria cuando se indica targetPrice");
            }
            if (r.pricingBasis() == null) {
                errors.add("pricingBasis", "obligatoria cuando se indica targetPrice");
            }
        }
        if (r.requiredDate().isBefore(BusinessCalendar.today(clock))) {
            errors.add("requiredDate", "no puede ser una fecha pasada");
        }
        if (r.pickupLocation().hasIncompleteCoordinates()) {
            errors.add("pickupLocation", "latitude y longitude deben enviarse juntas");
        }
        if (r.deliveryLocation().hasIncompleteCoordinates()) {
            errors.add("deliveryLocation", "latitude y longitude deben enviarse juntas");
        }
        if (r.pickupLocation().description().trim().equalsIgnoreCase(r.deliveryLocation().description().trim())) {
            errors.add("deliveryLocation", "el destino debe ser distinto del recojo");
        }
        errors.throwIfAny();
        if (r.relatedCommercialAgreementId() != null) {
            CommercialAgreement agreement = commercialAgreementRepository.findById(r.relatedCommercialAgreementId())
                    .orElseThrow(() -> new ResourceNotFoundException(CommercialAgreementService.NOT_FOUND_CODE,
                            "Acuerdo comercial no encontrado (relatedCommercialAgreementId)"));
            if (!agreement.isParty(r.requesterParticipantId())) {
                new ValidationErrors().add("relatedCommercialAgreementId",
                        "el solicitante no es parte de ese acuerdo comercial").throwIfAny();
            }
        }
        TransportListing listing = TransportListing.request(r.requesterParticipantId(), r.actingCapability(),
                r.cargoDescription().trim(), r.productType(), r.quantity(), r.unit(),
                r.pickupLocation().toEventLocation(), r.deliveryLocation().toEventLocation(), r.requiredDate(),
                r.refrigerationRequired(), r.targetPrice(), r.pricingBasis(), r.currency(),
                trim(r.specialRequirements()), r.relatedCommercialAgreementId(), Instant.now(clock));
        return toRequest(repository.save(listing));
    }

    @Transactional(readOnly = true)
    public TransportOfferResponse getOffer(UUID id) {
        return toOffer(find(id, TransportListingType.TRANSPORT_OFFER));
    }

    @Transactional(readOnly = true)
    public TransportRequestResponse getRequest(UUID id) {
        return toRequest(find(id, TransportListingType.TRANSPORT_REQUEST));
    }

    @Transactional(readOnly = true)
    public PageResponse<TransportListingSummary> search(TransportFilter f, int page, int size) {
        Specification<TransportListing> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (f.listingType() != null) {
                p.add(cb.equal(root.get("listingType"), f.listingType()));
            }
            if (f.location() != null && !f.location().isBlank()) {
                String like = "%" + f.location().trim().toLowerCase() + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("originDescription")), like),
                        cb.like(cb.lower(root.get("destinationDescription")), like),
                        cb.like(cb.lower(root.get("routesDescription")), like)));
            }
            if (f.status() != null) {
                p.add(cb.equal(root.get("status"), f.status()));
            }
            if (f.refrigeration() != null) {
                p.add(cb.equal(root.get("refrigeration"), f.refrigeration()));
            }
            if (f.participantId() != null) {
                p.add(cb.equal(root.get("participantId"), f.participantId()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.from(repository.findAll(spec, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))),
                TransportListingService::toSummary);
    }

    /** Resumen publico de una publicacion de transporte (mapa y notificaciones, Sprint 7). */
    @Transactional(readOnly = true)
    public TransportListingSummary summary(UUID id) {
        return toSummary(repository.findById(id).orElseThrow(
                () -> new ResourceNotFoundException(ProductListingService.NOT_FOUND_CODE, "Publicacion no encontrada")));
    }

    @Transactional
    public TransportListingSummary close(UUID id, UUID participantId, String reason) {
        TransportListing listing = repository.findByIdForUpdate(id).orElseThrow(
                () -> new ResourceNotFoundException(ProductListingService.NOT_FOUND_CODE, "Publicacion no encontrada"));
        if (!listing.getParticipantId().equals(participantId)) {
            throw new ForbiddenOperationException(ProductListingService.NOT_OWNER_CODE,
                    "Solo quien publico puede cerrar la publicacion");
        }
        if (listing.getStatus() == ListingStatus.CLOSED) {
            throw new BusinessConflictException(ProductListingService.NOT_ACTIVE_CODE, "La publicacion ya esta cerrada",
                    List.of());
        }
        Instant now = Instant.now(clock);
        listing.close(now);
        String why = "Publicacion cerrada" + (reason == null || reason.isBlank() ? "" : ": " + reason.trim());
        for (Negotiation n : negotiationRepository.findByTransportListingIdAndStatusIn(id,
                EnumSet.of(NegotiationStatus.PENDING, NegotiationStatus.COUNTEROFFERED))) {
            n.cancel(why, now);
        }
        return toSummary(listing);
    }

    private TransportListing find(UUID id, TransportListingType type) {
        return repository.findById(id).filter(l -> l.getListingType() == type).orElseThrow(
                () -> new ResourceNotFoundException(ProductListingService.NOT_FOUND_CODE, "Publicacion no encontrada"));
    }

    static void validateRate(PriceMode mode, Object price, Object basis, Object currency, String field,
            ValidationErrors errors) {
        if (mode == PriceMode.FIXED && price == null) {
            errors.add(field, "obligatorio con priceMode FIXED");
        }
        if (mode == PriceMode.QUOTE_REQUESTED && price != null) {
            errors.add(field, "no se indica con priceMode QUOTE_REQUESTED");
        }
        if (price != null) {
            if (currency == null) {
                errors.add("currency", "obligatoria cuando se indica " + field);
            }
            if (basis == null) {
                errors.add("pricingBasis", "obligatoria cuando se indica " + field);
            }
        }
    }

    static TransportOfferResponse toOffer(TransportListing l) {
        return new TransportOfferResponse(l.getId(), l.getListingType(), l.getParticipantId(), l.getVehicleType(),
                Quantities.normalize(l.getQuantity()), l.getUnit(), location(l.getOrigin()), l.getRoutesDescription(),
                l.getAvailableFrom(), l.getAvailableUntil(), l.isRefrigeration(), l.getPriceMode(), l.getUnitPrice(),
                l.getPricingBasis(), l.getCurrency(), l.getTerms(), l.getStatus(), l.getCreatedAt(), l.getUpdatedAt(),
                l.getClosedAt());
    }

    static TransportRequestResponse toRequest(TransportListing l) {
        return new TransportRequestResponse(l.getId(), l.getListingType(), l.getParticipantId(),
                l.getActingCapability(), l.getCargoDescription(), l.getProductType(),
                Quantities.normalize(l.getQuantity()), l.getUnit(), location(l.getOrigin()),
                location(l.getDestination()), l.getRequiredDate(), l.isRefrigeration(), l.getTerms(), l.getUnitPrice(),
                l.getPricingBasis(), l.getCurrency(), l.getRelatedCommercialAgreementId(), l.getStatus(),
                l.getCreatedAt(), l.getUpdatedAt(), l.getClosedAt());
    }

    static TransportListingSummary toSummary(TransportListing l) {
        EventLocation dest = l.getDestination();
        LocalDate date = l.getListingType() == TransportListingType.TRANSPORT_OFFER ? l.getAvailableFrom() : null;
        return new TransportListingSummary(l.getId(), l.getListingType(), l.getParticipantId(), l.getActingCapability(),
                l.getVehicleType(), l.getCargoDescription(), Quantities.normalize(l.getQuantity()), l.getUnit(),
                l.getOrigin().description(), dest == null ? null : dest.description(), date, l.getRequiredDate(),
                l.isRefrigeration(), l.getUnitPrice(), l.getPricingBasis(), l.getCurrency(), l.getStatus(),
                l.getCreatedAt(), l.getOrigin().latitude(), l.getOrigin().longitude());
    }

    private static LocationResponse location(EventLocation l) {
        return l == null ? null : new LocationResponse(l.description(), l.latitude(), l.longitude());
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
