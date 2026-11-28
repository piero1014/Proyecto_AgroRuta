package site.clikplus.App_AgroRuta.marketplace.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Join;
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
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.repository.ProductLotRepository;
import site.clikplus.App_AgroRuta.lots.service.LotService;
import site.clikplus.App_AgroRuta.lots.service.LotSubdivisionService;
import site.clikplus.App_AgroRuta.marketplace.domain.CommercialAgreement;
import site.clikplus.App_AgroRuta.marketplace.domain.CommercialAgreementLot;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListing;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListingLot;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListingType;
import site.clikplus.App_AgroRuta.marketplace.repository.CommercialAgreementRepository;
import site.clikplus.App_AgroRuta.marketplace.repository.ProductListingRepository;
import site.clikplus.App_AgroRuta.marketplace.web.dto.AgreementDtos.CommercialAgreementResponse;
import site.clikplus.App_AgroRuta.negotiations.domain.Negotiation;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationProposal;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventType;
import site.clikplus.App_AgroRuta.traceability.repository.LotEventRepository;

/**
 * Acuerdos comerciales y reserva transaccional de cantidades.
 * <p>
 * Orden de bloqueo (evita interbloqueos): primero la publicacion, luego los lotes en orden de UUID. La
 * division del Sprint 2 bloquea el mismo registro de lote y descuenta del mismo {@code availableQuantity},
 * por lo que una cantidad no puede venderse y dividirse a la vez.
 */
@Service
public class CommercialAgreementService {

    public static final String NOT_FOUND_CODE = "AGREEMENT_NOT_FOUND";
    public static final String NOT_ACTIVE_CODE = "AGREEMENT_NOT_ACTIVE";
    public static final String NOT_PARTY_CODE = "NOT_AGREEMENT_PARTY";

    private final CommercialAgreementRepository repository;
    private final ProductListingRepository listingRepository;
    private final ProductLotRepository lotRepository;
    private final LotEventRepository eventRepository;
    private final Clock clock;

    public CommercialAgreementService(CommercialAgreementRepository repository,
            ProductListingRepository listingRepository, ProductLotRepository lotRepository,
            LotEventRepository eventRepository, Clock clock) {
        this.repository = repository;
        this.listingRepository = listingRepository;
        this.lotRepository = lotRepository;
        this.eventRepository = eventRepository;
        this.clock = clock;
    }

    /**
     * Crea el acuerdo al aceptar la propuesta y compromete la cantidad. Debe invocarse dentro de la
     * transaccion de aceptacion con la publicacion ya bloqueada. Si algo falla, la transaccion completa
     * (incluido el cambio de estado de la negociacion) se revierte.
     */
    @Transactional
    public CommercialAgreement createFromAcceptance(ProductListing listing, Negotiation negotiation,
            NegotiationProposal proposal, Instant now) {
        if (listing.getStatus() == ListingStatus.CLOSED) {
            throw new BusinessConflictException(ProductListingService.NOT_ACTIVE_CODE,
                    "La publicacion esta cerrada", List.of());
        }
        BigDecimal quantity = proposal.getQuantity();
        if (quantity.compareTo(listing.remaining()) > 0) {
            throw insufficient("solicitado " + plain(quantity) + " " + listing.getUnit() + ", disponible en la publicacion "
                    + plain(listing.remaining()) + " " + listing.getUnit());
        }

        boolean ownerSells = listing.getListingType() == ProductListingType.OFFER;
        UUID sellerId = ownerSells ? negotiation.getRecipientParticipantId() : negotiation.getRequesterParticipantId();
        ParticipantCapability sellerCap = ownerSells ? negotiation.getRecipientCapability()
                : negotiation.getRequesterCapability();
        UUID buyerId = ownerSells ? negotiation.getRequesterParticipantId() : negotiation.getRecipientParticipantId();
        ParticipantCapability buyerCap = ownerSells ? negotiation.getRequesterCapability()
                : negotiation.getRecipientCapability();

        CommercialAgreement agreement = new CommercialAgreement(negotiation.getId(), listing, sellerId, sellerCap,
                buyerId, buyerCap, quantity, proposal.getUnitPrice(), proposal.getCurrency(), proposal.getTotalAmount(),
                proposal.getMessage(), now);

        // Asignacion a lotes (solo ofertas con lotes): en el orden de los items, limitado por lo ofrecido de
        // cada linea y por el disponible real del lote.
        List<ProductListingLot> items = listing.getItems();
        Map<UUID, ProductLot> lockedLots = lockLots(items.stream().map(ProductListingLot::getLotId).toList());
        BigDecimal pending = quantity;
        for (ProductListingLot item : items) {
            if (pending.signum() == 0) {
                break;
            }
            ProductLot lot = lockedLots.get(item.getLotId());
            BigDecimal take = pending.min(item.remaining()).min(lot.getAvailableQuantity());
            if (take.signum() > 0) {
                item.commit(take);
                lot.commitForSale(take, now);
                agreement.addLot(item.getId(), lot.getId(), lot.getCode(), lot.getRootLotId(), take);
                pending = pending.subtract(take);
            }
        }
        if (!items.isEmpty() && pending.signum() > 0) {
            throw insufficient("los lotes asociados no tienen disponible suficiente; faltan " + plain(pending) + " "
                    + listing.getUnit());
        }
        listing.commit(quantity, now);
        CommercialAgreement saved = repository.save(agreement);

        for (CommercialAgreementLot l : saved.getLots()) {
            eventRepository.save(LotEvent.system(l.getLotId(), LotEventType.SALE_AGREED, now,
                    "Cantidad comprometida en acuerdo comercial (" + plain(l.getQuantity()) + " " + l.getUnit() + ")",
                    null).withQuantity(l.getQuantity(), l.getUnit()).withRelatedOperation(saved.getId()).asPrivate());
        }
        return saved;
    }

    /** Cancela un acuerdo activo (cualquiera de las partes) y libera la cantidad en publicacion y lotes. */
    @Transactional
    public CommercialAgreementResponse cancel(UUID agreementId, UUID participantId, String reason) {
        // Orden de bloqueo: publicacion -> acuerdo -> lotes. El acuerdo se carga recien despues del bloqueo
        // para que dos cancelaciones simultaneas no liberen dos veces la misma cantidad.
        UUID listingId = repository.findListingIdById(agreementId)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Acuerdo no encontrado"));
        ProductListing listing = listingRepository.findByIdForUpdate(listingId).orElseThrow();
        CommercialAgreement agreement = repository.findByIdForUpdate(agreementId).orElseThrow();
        if (!agreement.isParty(participantId)) {
            throw new ForbiddenOperationException(NOT_PARTY_CODE, "Solo las partes pueden cancelar el acuerdo");
        }
        if (agreement.getStatus() != AgreementStatus.ACTIVE) {
            throw new BusinessConflictException(NOT_ACTIVE_CODE, "El acuerdo no esta activo", List.of());
        }
        Instant now = Instant.now(clock);
        Map<UUID, ProductListingLot> itemsById = new LinkedHashMap<>();
        listing.getItems().forEach(i -> itemsById.put(i.getId(), i));
        Map<UUID, ProductLot> lots = lockLots(agreement.getLots().stream().map(CommercialAgreementLot::getLotId).toList());
        for (CommercialAgreementLot l : agreement.getLots()) {
            lots.get(l.getLotId()).releaseCommitment(l.getQuantity(), now);
            itemsById.get(l.getListingItemId()).release(l.getQuantity());
            eventRepository.save(LotEvent.system(l.getLotId(), LotEventType.SALE_AGREEMENT_CANCELLED, now,
                    "Acuerdo comercial cancelado; cantidad liberada (" + plain(l.getQuantity()) + " " + l.getUnit()
                            + ")", null)
                    .withQuantity(l.getQuantity(), l.getUnit()).withRelatedOperation(agreement.getId()).asPrivate());
        }
        listing.release(agreement.getQuantity(), now);
        agreement.cancel(reason == null || reason.isBlank() ? null : reason.trim(), now);
        return CommercialAgreementResponse.of(agreement);
    }

    @Transactional(readOnly = true)
    public CommercialAgreementResponse get(UUID id) {
        return CommercialAgreementResponse.of(repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Acuerdo no encontrado")));
    }

    @Transactional(readOnly = true)
    public CommercialAgreementResponse getByNegotiation(UUID negotiationId) {
        return repository.findByNegotiationId(negotiationId).map(CommercialAgreementResponse::of).orElse(null);
    }

    /** Historial comercial: por participante, por lote, por lote original (toda la genealogia) y por estado. */
    @Transactional(readOnly = true)
    public PageResponse<CommercialAgreementResponse> search(UUID participantId, UUID lotId, UUID rootLotId,
            AgreementStatus status, int page, int size) {
        Specification<CommercialAgreement> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (participantId != null) {
                p.add(cb.or(cb.equal(root.get("sellerParticipantId"), participantId),
                        cb.equal(root.get("buyerParticipantId"), participantId)));
            }
            if (lotId != null || rootLotId != null) {
                Join<CommercialAgreement, CommercialAgreementLot> lots = root.join("lots");
                if (lotId != null) {
                    p.add(cb.equal(lots.get("lotId"), lotId));
                }
                if (rootLotId != null) {
                    p.add(cb.equal(lots.get("rootLotId"), rootLotId));
                }
                query.distinct(true);
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.from(repository.findAll(spec, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "acceptedAt"))),
                CommercialAgreementResponse::of);
    }

    /** Bloquea los lotes en orden de UUID (orden global consistente). */
    private Map<UUID, ProductLot> lockLots(List<UUID> lotIds) {
        Map<UUID, ProductLot> locked = new LinkedHashMap<>();
        lotIds.stream().distinct().sorted(Comparator.naturalOrder()).forEach(id -> locked.put(id,
                lotRepository.findByIdForUpdate(id).orElseThrow(
                        () -> new ResourceNotFoundException(LotService.NOT_FOUND_CODE, "Lote no encontrado"))));
        return locked;
    }

    private static BusinessConflictException insufficient(String detail) {
        return new BusinessConflictException(LotSubdivisionService.INSUFFICIENT_QUANTITY_CODE,
                "La cantidad supera lo disponible", List.of(new ApiError.FieldErrorDetail("quantity", detail)));
    }

    private static String plain(BigDecimal value) {
        return Quantities.normalize(value).toPlainString();
    }
}
