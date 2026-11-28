package site.clikplus.App_AgroRuta.logistics.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import site.clikplus.App_AgroRuta.common.commerce.AgreementStatus;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.common.error.ApiError;
import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.logistics.domain.LogisticsAgreement;
import site.clikplus.App_AgroRuta.logistics.domain.TransportListing;
import site.clikplus.App_AgroRuta.logistics.domain.TransportListingType;
import site.clikplus.App_AgroRuta.logistics.repository.LogisticsAgreementRepository;
import site.clikplus.App_AgroRuta.logistics.repository.TransportListingRepository;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.LogisticsAgreementResponse;
import site.clikplus.App_AgroRuta.lots.service.LotSubdivisionService;
import site.clikplus.App_AgroRuta.marketplace.service.CommercialAgreementService;
import site.clikplus.App_AgroRuta.marketplace.service.ProductListingService;
import site.clikplus.App_AgroRuta.negotiations.domain.Negotiation;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationProposal;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperation;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperationStatus;
import site.clikplus.App_AgroRuta.transport.repository.TransportOperationRepository;

/** Acuerdos logisticos (servicio de transporte), separados de los acuerdos comerciales. */
@Service
public class LogisticsAgreementService {

    private final LogisticsAgreementRepository repository;
    private final TransportListingRepository listingRepository;
    private final TransportOperationRepository operationRepository;
    private final Clock clock;

    public LogisticsAgreementService(LogisticsAgreementRepository repository,
            TransportListingRepository listingRepository, TransportOperationRepository operationRepository,
            Clock clock) {
        this.repository = repository;
        this.listingRepository = listingRepository;
        this.operationRepository = operationRepository;
        this.clock = clock;
    }

    /** Se invoca dentro de la transaccion de aceptacion, con la publicacion de transporte ya bloqueada. */
    @Transactional
    public LogisticsAgreement createFromAcceptance(TransportListing listing, Negotiation n, NegotiationProposal p,
            Instant now) {
        if (!listing.isActive()) {
            throw new BusinessConflictException(ProductListingService.NOT_ACTIVE_CODE,
                    "La publicacion de transporte no esta activa (" + listing.getStatus() + ")", List.of());
        }
        if (p.getQuantity().compareTo(listing.getQuantity()) > 0) {
            String what = listing.getListingType() == TransportListingType.TRANSPORT_OFFER ? "capacidad" : "carga solicitada";
            throw new BusinessConflictException(LotSubdivisionService.INSUFFICIENT_QUANTITY_CODE,
                    "La cantidad supera la " + what, List.of(new ApiError.FieldErrorDetail("quantity",
                            what + " " + Quantities.normalize(listing.getQuantity()).toPlainString() + " "
                                    + listing.getUnit())));
        }
        boolean ownerIsCarrier = listing.getListingType() == TransportListingType.TRANSPORT_OFFER;
        UUID carrierId = ownerIsCarrier ? n.getRecipientParticipantId() : n.getRequesterParticipantId();
        UUID shipperId = ownerIsCarrier ? n.getRequesterParticipantId() : n.getRecipientParticipantId();
        ParticipantCapability shipperCap = ownerIsCarrier ? n.getRequesterCapability() : n.getRecipientCapability();

        LogisticsAgreement agreement = new LogisticsAgreement(n.getId(), listing, carrierId, shipperId, shipperCap,
                n.getCargoDescription(), p.getQuantity(), p.getUnit(), n.getPickupLocationDescription(),
                n.getDeliveryLocationDescription(), n.getServiceDate(),
                // oferta: el vehiculo ofrecido es refrigerado; solicitud: se requiere refrigeracion
                listing.isRefrigeration(), p.getUnitPrice(), p.getPricingBasis(), p.getCurrency(),
                p.getTotalAmount(), p.getMessage(), ownerIsCarrier ? null : listing.getRelatedCommercialAgreementId(),
                now);
        listing.markFulfilled(now);
        return repository.save(agreement);
    }

    @Transactional
    public LogisticsAgreementResponse cancel(UUID id, UUID participantId, String reason) {
        // Orden de bloqueo: publicacion -> acuerdo (el acuerdo se carga despues del bloqueo).
        UUID listingId = repository.findListingIdById(id)
                .orElseThrow(() -> new ResourceNotFoundException(CommercialAgreementService.NOT_FOUND_CODE,
                        "Acuerdo no encontrado"));
        TransportListing listing = listingRepository.findByIdForUpdate(listingId).orElseThrow();
        LogisticsAgreement agreement = repository.findByIdForUpdate(id).orElseThrow();
        if (!agreement.isParty(participantId)) {
            throw new ForbiddenOperationException(CommercialAgreementService.NOT_PARTY_CODE,
                    "Solo las partes pueden cancelar el acuerdo");
        }
        if (agreement.getStatus() != AgreementStatus.ACTIVE) {
            throw new BusinessConflictException(CommercialAgreementService.NOT_ACTIVE_CODE, "El acuerdo no esta activo",
                    List.of());
        }
        Instant now = Instant.now(clock);
        // (Sprint 4) Un transporte ya iniciado no se cancela desde el acuerdo; uno no iniciado se cancela con el.
        for (TransportOperation op : operationRepository.findByLogisticsAgreementIdAndStatusNot(id,
                TransportOperationStatus.CANCELLED)) {
            if (!op.isIn(TransportOperationStatus.CANCELLABLE)) {
                throw new BusinessConflictException("TRANSPORT_ALREADY_STARTED",
                        "El transporte de este acuerdo ya inicio (" + op.getStatus() + "); no se puede cancelar el acuerdo",
                        List.of());
            }
            op.cancel("Acuerdo logistico cancelado" + (reason == null || reason.isBlank() ? "" : ": " + reason.trim()),
                    now);
        }
        if (listing.getStatus() == ListingStatus.FULLY_COMMITTED) {
            listing.reopenIfFulfilled(now);
        }
        agreement.cancel(reason == null || reason.isBlank() ? null : reason.trim(), now);
        return LogisticsAgreementResponse.of(agreement);
    }

    @Transactional(readOnly = true)
    public LogisticsAgreementResponse get(UUID id) {
        return LogisticsAgreementResponse.of(repository.findById(id).orElseThrow(
                () -> new ResourceNotFoundException(CommercialAgreementService.NOT_FOUND_CODE, "Acuerdo no encontrado")));
    }

    @Transactional(readOnly = true)
    public LogisticsAgreementResponse getByNegotiation(UUID negotiationId) {
        return repository.findByNegotiationId(negotiationId).map(LogisticsAgreementResponse::of).orElse(null);
    }

    @Transactional(readOnly = true)
    public PageResponse<LogisticsAgreementResponse> search(UUID participantId, UUID relatedCommercialAgreementId,
            AgreementStatus status, int page, int size) {
        Specification<LogisticsAgreement> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (participantId != null) {
                p.add(cb.or(cb.equal(root.get("carrierParticipantId"), participantId),
                        cb.equal(root.get("shipperParticipantId"), participantId)));
            }
            if (relatedCommercialAgreementId != null) {
                p.add(cb.equal(root.get("relatedCommercialAgreementId"), relatedCommercialAgreementId));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.from(repository.findAll(spec, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "acceptedAt"))),
                LogisticsAgreementResponse::of);
    }
}
