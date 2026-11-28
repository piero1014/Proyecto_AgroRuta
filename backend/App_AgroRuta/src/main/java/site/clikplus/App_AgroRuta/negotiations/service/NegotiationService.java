package site.clikplus.App_AgroRuta.negotiations.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import site.clikplus.App_AgroRuta.common.commerce.BusinessCalendar;
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.commerce.PriceMode;
import site.clikplus.App_AgroRuta.common.commerce.PricingBasis;
import site.clikplus.App_AgroRuta.common.error.ApiError;
import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.logistics.domain.LogisticsAgreement;
import site.clikplus.App_AgroRuta.logistics.domain.TransportListing;
import site.clikplus.App_AgroRuta.logistics.domain.TransportListingType;
import site.clikplus.App_AgroRuta.logistics.repository.LogisticsAgreementRepository;
import site.clikplus.App_AgroRuta.logistics.repository.TransportListingRepository;
import site.clikplus.App_AgroRuta.logistics.service.LogisticsAgreementService;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.LogisticsAgreementResponse;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.lots.service.LotSubdivisionService;
import site.clikplus.App_AgroRuta.marketplace.domain.CommercialAgreement;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListing;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListingType;
import site.clikplus.App_AgroRuta.marketplace.repository.CommercialAgreementRepository;
import site.clikplus.App_AgroRuta.marketplace.repository.ProductListingRepository;
import site.clikplus.App_AgroRuta.marketplace.service.CommercialAgreementService;
import site.clikplus.App_AgroRuta.marketplace.service.ProductListingService;
import site.clikplus.App_AgroRuta.marketplace.web.dto.AgreementDtos.CommercialAgreementResponse;
import site.clikplus.App_AgroRuta.negotiations.domain.Negotiation;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationMarket;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationProposal;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationStatus;
import site.clikplus.App_AgroRuta.negotiations.domain.ProposalTerms;
import site.clikplus.App_AgroRuta.negotiations.repository.NegotiationRepository;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.AcceptanceResponse;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.CounterofferRequest;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.NegotiationResponse;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.OpenProductNegotiationRequest;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.OpenTransportNegotiationRequest;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.ProposalResponse;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.TransportDetails;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.service.ParticipantService;
import site.clikplus.App_AgroRuta.participants.web.dto.ParticipantDtos.PartyRef;

/**
 * Motor de negociacion comun a ambos mercados: cotizacion, contraofertas alternadas, aceptacion (crea el
 * acuerdo y reserva cantidades en la misma transaccion), rechazo, cancelacion y vencimiento.
 * <p>
 * Sin autenticacion (Sprint 3): el participante que actua se declara con {@code participantId} y se valida
 * que sea parte de la negociacion y que sea su turno.
 */
@Service
public class NegotiationService {

    public static final String NOT_FOUND_CODE = "NEGOTIATION_NOT_FOUND";
    public static final String CLOSED_CODE = "NEGOTIATION_CLOSED";
    public static final String NOT_PARTY_CODE = "NOT_NEGOTIATION_PARTY";
    public static final String NOT_YOUR_TURN_CODE = "NOT_YOUR_TURN";

    private final NegotiationRepository repository;
    private final ProductListingRepository productListingRepository;
    private final TransportListingRepository transportListingRepository;
    private final CommercialAgreementRepository commercialAgreementRepository;
    private final LogisticsAgreementRepository logisticsAgreementRepository;
    private final CommercialAgreementService commercialAgreementService;
    private final LogisticsAgreementService logisticsAgreementService;
    private final ParticipantService participantService;
    private final Clock clock;

    public NegotiationService(NegotiationRepository repository, ProductListingRepository productListingRepository,
            TransportListingRepository transportListingRepository,
            CommercialAgreementRepository commercialAgreementRepository,
            LogisticsAgreementRepository logisticsAgreementRepository,
            CommercialAgreementService commercialAgreementService,
            LogisticsAgreementService logisticsAgreementService, ParticipantService participantService,
            Clock clock) {
        this.repository = repository;
        this.productListingRepository = productListingRepository;
        this.transportListingRepository = transportListingRepository;
        this.commercialAgreementRepository = commercialAgreementRepository;
        this.logisticsAgreementRepository = logisticsAgreementRepository;
        this.commercialAgreementService = commercialAgreementService;
        this.logisticsAgreementService = logisticsAgreementService;
        this.participantService = participantService;
        this.clock = clock;
    }

    // ================================================================== apertura

    @Transactional
    public NegotiationResponse openOnProductListing(UUID listingId, OpenProductNegotiationRequest r) {
        ProductListing listing = productListingRepository.findById(listingId).orElseThrow(
                () -> new ResourceNotFoundException(ProductListingService.NOT_FOUND_CODE, "Publicacion no encontrada"));
        requireListingActive(listing.isActive(), listing.getStatus().name());
        boolean isOffer = listing.getListingType() == ProductListingType.OFFER;
        participantService.requireActing(r.participantId(), r.actingCapability(),
                isOffer ? ParticipantCapability.PRODUCT_BUYER_SIDE : ParticipantCapability.PRODUCT_SELLER_SIDE,
                "participantId");
        requireNotOwner(listing.getParticipantId(), r.participantId());
        Instant now = Instant.now(clock);
        ProposalTerms terms = productTerms(listing, r.participantId(), r.quantity(), r.unit(), r.unitPrice(),
                PricingBasis.PER_UNIT, r.currency(), r.message(), r.expiresAt(), now);
        Negotiation n = Negotiation.forProductListing(listingId, r.participantId(), r.actingCapability(),
                listing.getParticipantId(), listing.getActingCapability(), terms, now);
        return toResponse(repository.save(n), now);
    }

    @Transactional
    public NegotiationResponse openOnTransportListing(UUID listingId, OpenTransportNegotiationRequest r) {
        TransportListing listing = transportListingRepository.findById(listingId).orElseThrow(
                () -> new ResourceNotFoundException(ProductListingService.NOT_FOUND_CODE, "Publicacion no encontrada"));
        requireListingActive(listing.isActive(), listing.getStatus().name());
        boolean isOffer = listing.getListingType() == TransportListingType.TRANSPORT_OFFER;
        participantService.requireActing(r.participantId(), r.actingCapability(),
                isOffer ? ParticipantCapability.ANY : ParticipantCapability.CARRIER_SIDE, "participantId");
        requireNotOwner(listing.getParticipantId(), r.participantId());
        Instant now = Instant.now(clock);

        String cargo;
        String pickup;
        String delivery;
        LocalDate serviceDate;
        if (isOffer) {
            ValidationErrors errors = new ValidationErrors();
            if (isBlank(r.cargoDescription())) {
                errors.add("cargoDescription", "obligatorio al contratar una oferta de transporte");
            }
            if (isBlank(r.pickupLocationDescription())) {
                errors.add("pickupLocationDescription", "obligatorio al contratar una oferta de transporte");
            }
            if (isBlank(r.deliveryLocationDescription())) {
                errors.add("deliveryLocationDescription", "obligatorio al contratar una oferta de transporte");
            }
            if (r.serviceDate() == null) {
                errors.add("serviceDate", "obligatorio al contratar una oferta de transporte");
            } else {
                if (r.serviceDate().isBefore(BusinessCalendar.today(clock))
                        || r.serviceDate().isBefore(listing.getAvailableFrom())
                        || (listing.getAvailableUntil() != null && r.serviceDate().isAfter(listing.getAvailableUntil()))) {
                    errors.add("serviceDate", "fuera de la disponibilidad del transportista o en el pasado");
                }
            }
            errors.throwIfAny();
            cargo = r.cargoDescription().trim();
            pickup = r.pickupLocationDescription().trim();
            delivery = r.deliveryLocationDescription().trim();
            serviceDate = r.serviceDate();
        } else {
            cargo = listing.getCargoDescription();
            pickup = listing.getOrigin().description();
            delivery = listing.getDestination().description();
            serviceDate = listing.getRequiredDate();
        }
        ProposalTerms terms = transportTerms(listing, r.participantId(), r.quantity(), r.unit(), r.unitPrice(),
                r.pricingBasis(), r.currency(), r.message(), r.expiresAt(), now);
        Negotiation n = Negotiation.forTransportListing(listingId, r.participantId(), r.actingCapability(),
                listing.getParticipantId(), listing.getActingCapability(), cargo, pickup, delivery, serviceDate, terms,
                now);
        return toResponse(repository.save(n), now);
    }

    // ================================================================== acciones

    @Transactional(noRollbackFor = NegotiationExpiredException.class)
    public NegotiationResponse counteroffer(UUID id, CounterofferRequest r) {
        Negotiation n = find(id);
        Instant now = Instant.now(clock);
        requireActionable(n, r.participantId(), now, true);
        NegotiationProposal last = n.lastProposal();
        BigDecimal quantity = r.quantity() != null ? r.quantity() : last.getQuantity();
        LotUnit unit = r.unit() != null ? r.unit() : last.getUnit();
        BigDecimal unitPrice = r.unitPrice() != null ? r.unitPrice() : last.getUnitPrice();
        PricingBasis basis = r.pricingBasis() != null ? r.pricingBasis() : last.getPricingBasis();
        Currency currency = r.currency() != null ? r.currency() : last.getCurrency();
        ProposalTerms terms;
        if (n.getMarket() == NegotiationMarket.PRODUCT) {
            ProductListing listing = productListingRepository.findById(n.getProductListingId()).orElseThrow();
            requireListingActive(listing.isActive(), listing.getStatus().name());
            terms = productTerms(listing, r.participantId(), quantity, unit, unitPrice, basis, currency, r.message(),
                    r.expiresAt(), now);
        } else {
            TransportListing listing = transportListingRepository.findById(n.getTransportListingId()).orElseThrow();
            requireListingActive(listing.isActive(), listing.getStatus().name());
            terms = transportTerms(listing, r.participantId(), quantity, unit, unitPrice, basis, currency, r.message(),
                    r.expiresAt(), now);
        }
        n.counteroffer(terms, now);
        repository.flush(); // asigna id a la nueva propuesta y detecta conflictos de version antes de responder
        return toResponse(n, now);
    }

    /**
     * Acepta la ultima propuesta. En la misma transaccion: bloquea la publicacion (y los lotes), valida y
     * reserva la cantidad, crea el acuerdo y cierra la negociacion. Si la reserva falla, no cambia nada.
     */
    @Transactional(noRollbackFor = NegotiationExpiredException.class)
    public AcceptanceResponse accept(UUID id, UUID participantId) {
        Negotiation n = find(id);
        Instant now = Instant.now(clock);
        requireActionable(n, participantId, now, true);
        NegotiationProposal proposal = n.lastProposal();
        CommercialAgreementResponse commercial = null;
        LogisticsAgreementResponse logistics = null;
        if (n.getMarket() == NegotiationMarket.PRODUCT) {
            ProductListing listing = productListingRepository.findByIdForUpdate(n.getProductListingId()).orElseThrow();
            CommercialAgreement a = commercialAgreementService.createFromAcceptance(listing, n, proposal, now);
            n.accept(now);
            commercial = CommercialAgreementResponse.of(a);
        } else {
            TransportListing listing = transportListingRepository.findByIdForUpdate(n.getTransportListingId())
                    .orElseThrow();
            LogisticsAgreement a = logisticsAgreementService.createFromAcceptance(listing, n, proposal, now);
            n.accept(now);
            logistics = LogisticsAgreementResponse.of(a);
        }
        NegotiationResponse negotiation = toResponse(n, now, commercial == null ? null : commercial.id(),
                logistics == null ? null : logistics.id());
        return new AcceptanceResponse(negotiation, commercial, logistics);
    }

    @Transactional(noRollbackFor = NegotiationExpiredException.class)
    public NegotiationResponse reject(UUID id, UUID participantId, String reason) {
        Negotiation n = find(id);
        Instant now = Instant.now(clock);
        requireActionable(n, participantId, now, true);
        n.reject(trimToNull(reason), now);
        return toResponse(n, now);
    }

    /** Cualquiera de las partes puede cancelar una negociacion abierta, sin importar el turno. */
    @Transactional(noRollbackFor = NegotiationExpiredException.class)
    public NegotiationResponse cancel(UUID id, UUID participantId, String reason) {
        Negotiation n = find(id);
        Instant now = Instant.now(clock);
        requireActionable(n, participantId, now, false);
        n.cancel(trimToNull(reason), now);
        return toResponse(n, now);
    }

    // ================================================================== consulta

    @Transactional(readOnly = true)
    public NegotiationResponse get(UUID id) {
        return toResponse(find(id), Instant.now(clock));
    }

    @Transactional(readOnly = true)
    public PageResponse<NegotiationResponse> search(UUID participantId, UUID listingId, NegotiationStatus status,
            NegotiationMarket market, int page, int size) {
        Specification<Negotiation> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (participantId != null) {
                p.add(cb.or(cb.equal(root.get("requesterParticipantId"), participantId),
                        cb.equal(root.get("recipientParticipantId"), participantId)));
            }
            if (listingId != null) {
                p.add(cb.or(cb.equal(root.get("productListingId"), listingId),
                        cb.equal(root.get("transportListingId"), listingId)));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (market != null) {
                p.add(cb.equal(root.get("market"), market));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        Instant now = Instant.now(clock);
        return PageResponse.from(repository.findAll(spec, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt"))),
                n -> toResponse(n, now));
    }

    // ================================================================== validaciones

    private Negotiation find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Negociacion no encontrada"));
    }

    /**
     * Orden: parte (403) -> finalizada (409 NEGOTIATION_CLOSED) -> vencida (se persiste EXPIRED, 409) ->
     * turno (409 NOT_YOUR_TURN, solo si {@code requireTurn}).
     */
    private static void requireActionable(Negotiation n, UUID participantId, Instant now, boolean requireTurn) {
        if (!n.isParty(participantId)) {
            throw new ForbiddenOperationException(NOT_PARTY_CODE, "El participante no es parte de la negociacion");
        }
        if (!n.getStatus().isOpen()) {
            throw new BusinessConflictException(CLOSED_CODE,
                    "La negociacion ya finalizo (" + n.getStatus() + ") y no admite cambios", List.of());
        }
        if (n.lastProposal().isExpired(now)) {
            n.expire(now);
            throw new NegotiationExpiredException();
        }
        if (requireTurn && !n.isTurnOf(participantId)) {
            throw new BusinessConflictException(NOT_YOUR_TURN_CODE,
                    "No es su turno: la ultima propuesta es suya y debe responder la otra parte", List.of());
        }
    }

    private static void requireListingActive(boolean active, String status) {
        if (!active) {
            throw new BusinessConflictException(ProductListingService.NOT_ACTIVE_CODE,
                    "La publicacion no esta activa (" + status + ")", List.of());
        }
    }

    private static void requireNotOwner(UUID ownerId, UUID participantId) {
        if (ownerId.equals(participantId)) {
            new ValidationErrors().add("participantId", "no puede negociar sobre su propia publicacion").throwIfAny();
        }
    }

    private static ProposalTerms productTerms(ProductListing listing, UUID by, BigDecimal quantity, LotUnit unit,
            BigDecimal unitPrice, PricingBasis basis, Currency currency, String message, OffsetDateTime expiresAt,
            Instant now) {
        ValidationErrors errors = new ValidationErrors();
        if (unit != listing.getUnit()) {
            errors.add("unit", "debe ser " + listing.getUnit() + " (unidad de la publicacion)");
        }
        if (basis != PricingBasis.PER_UNIT) {
            errors.add("pricingBasis", "en productos el precio es por unidad (PER_UNIT)");
        }
        if (listing.getListingType() == ProductListingType.OFFER && listing.getPriceMode() == PriceMode.FIXED
                && (unitPrice.compareTo(listing.getUnitPrice()) != 0 || currency != listing.getCurrency())) {
            errors.add("unitPrice", "la oferta tiene precio fijo " + listing.getUnitPrice().stripTrailingZeros()
                    .toPlainString() + " " + listing.getCurrency() + "; solo se negocia la cantidad");
        }
        validateExpiry(expiresAt, now, errors);
        errors.throwIfAny();
        if (quantity.compareTo(listing.remaining()) > 0) {
            throw insufficient("disponible en la publicacion " + Quantities.normalize(listing.remaining()).toPlainString()
                    + " " + listing.getUnit());
        }
        return new ProposalTerms(by, quantity, unit, unitPrice, basis, currency, trimToNull(message),
                expiresAt == null ? null : expiresAt.toInstant());
    }

    private static ProposalTerms transportTerms(TransportListing listing, UUID by, BigDecimal quantity, LotUnit unit,
            BigDecimal unitPrice, PricingBasis basis, Currency currency, String message, OffsetDateTime expiresAt,
            Instant now) {
        ValidationErrors errors = new ValidationErrors();
        if (unit != listing.getUnit()) {
            errors.add("unit", "debe ser " + listing.getUnit() + " (unidad de la publicacion)");
        }
        if (listing.getListingType() == TransportListingType.TRANSPORT_OFFER && listing.getPriceMode() == PriceMode.FIXED
                && (unitPrice.compareTo(listing.getUnitPrice()) != 0 || basis != listing.getPricingBasis()
                        || currency != listing.getCurrency())) {
            errors.add("unitPrice", "la oferta de transporte tiene tarifa fija "
                    + listing.getUnitPrice().stripTrailingZeros().toPlainString() + " " + listing.getCurrency() + " "
                    + listing.getPricingBasis());
        }
        validateExpiry(expiresAt, now, errors);
        errors.throwIfAny();
        if (quantity.compareTo(listing.getQuantity()) > 0) {
            String what = listing.getListingType() == TransportListingType.TRANSPORT_OFFER ? "capacidad" : "carga solicitada";
            throw insufficient(what + " " + Quantities.normalize(listing.getQuantity()).toPlainString() + " "
                    + listing.getUnit());
        }
        return new ProposalTerms(by, quantity, unit, unitPrice, basis, currency, trimToNull(message),
                expiresAt == null ? null : expiresAt.toInstant());
    }

    private static void validateExpiry(OffsetDateTime expiresAt, Instant now, ValidationErrors errors) {
        if (expiresAt != null && !expiresAt.toInstant().isAfter(now)) {
            errors.add("expiresAt", "debe ser una fecha futura");
        }
    }

    private static BusinessConflictException insufficient(String detail) {
        return new BusinessConflictException(LotSubdivisionService.INSUFFICIENT_QUANTITY_CODE,
                "La cantidad propuesta supera lo disponible", List.of(new ApiError.FieldErrorDetail("quantity", detail)));
    }

    // ================================================================== mapeo

    private NegotiationResponse toResponse(Negotiation n, Instant now) {
        UUID commercialId = null;
        UUID logisticsId = null;
        if (n.getStatus() == NegotiationStatus.ACCEPTED && n.getId() != null) {
            commercialId = commercialAgreementRepository.findByNegotiationId(n.getId()).map(CommercialAgreement::getId)
                    .orElse(null);
            logisticsId = logisticsAgreementRepository.findByNegotiationId(n.getId()).map(LogisticsAgreement::getId)
                    .orElse(null);
        }
        return toResponse(n, now, commercialId, logisticsId);
    }

    private static NegotiationResponse toResponse(Negotiation n, Instant now, UUID commercialId, UUID logisticsId) {
        NegotiationStatus effective = n.getStatus().isOpen() && n.lastProposal().isExpired(now)
                ? NegotiationStatus.EXPIRED : n.getStatus();
        UUID awaiting = null;
        if (effective.isOpen()) {
            UUID lastBy = n.lastProposal().getProposedByParticipantId();
            awaiting = lastBy.equals(n.getRequesterParticipantId()) ? n.getRecipientParticipantId()
                    : n.getRequesterParticipantId();
        }
        TransportDetails details = n.getMarket() == NegotiationMarket.TRANSPORT
                ? new TransportDetails(n.getCargoDescription(), n.getPickupLocationDescription(),
                        n.getDeliveryLocationDescription(), n.getServiceDate())
                : null;
        return new NegotiationResponse(n.getId(), n.getMarket(),
                n.getMarket() == NegotiationMarket.PRODUCT ? n.getProductListingId() : n.getTransportListingId(),
                new PartyRef(n.getRequesterParticipantId(), n.getRequesterCapability()),
                new PartyRef(n.getRecipientParticipantId(), n.getRecipientCapability()), n.getStatus(), effective,
                awaiting, details, n.getProposals().stream().map(ProposalResponse::of).toList(),
                n.getAcceptedProposalId(), commercialId, logisticsId, n.getCloseReason(), n.getCreatedAt(),
                n.getUpdatedAt(), n.getClosedAt());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
