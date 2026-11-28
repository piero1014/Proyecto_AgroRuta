package site.clikplus.App_AgroRuta.transport.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import site.clikplus.App_AgroRuta.common.commerce.AgreementStatus;
import site.clikplus.App_AgroRuta.common.error.ApiError;
import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.BusinessValidationException;
import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.logistics.domain.LogisticsAgreement;
import site.clikplus.App_AgroRuta.logistics.repository.LogisticsAgreementRepository;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.domain.TraceabilityStatus;
import site.clikplus.App_AgroRuta.lots.repository.ProductLotRepository;
import site.clikplus.App_AgroRuta.lots.service.LotService;
import site.clikplus.App_AgroRuta.lots.service.LotSubdivisionService;
import site.clikplus.App_AgroRuta.marketplace.domain.CommercialAgreement;
import site.clikplus.App_AgroRuta.marketplace.domain.CommercialAgreementLot;
import site.clikplus.App_AgroRuta.marketplace.repository.CommercialAgreementRepository;
import site.clikplus.App_AgroRuta.marketplace.service.CommercialAgreementService;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.service.ParticipantService;
import site.clikplus.App_AgroRuta.traceability.domain.EventLocation;
import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventType;
import site.clikplus.App_AgroRuta.traceability.repository.LotEventRepository;
import site.clikplus.App_AgroRuta.transport.domain.Delivery;
import site.clikplus.App_AgroRuta.transport.domain.ReceptionStatus;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperation;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperationLot;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperationStatus;
import site.clikplus.App_AgroRuta.transport.repository.DeliveryRepository;
import site.clikplus.App_AgroRuta.transport.repository.TransportOperationRepository;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.AssignVehicleRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.CargoLotRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.CargoLotResponse;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.CreateTransportOperationRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.DeliveredLotRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.DeliveryRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.DeliveryResponse;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.TransportOperationResponse;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.VehicleResponse;

/**
 * Ejecucion de acuerdos logisticos: creacion, asignacion de vehiculo, preparacion de carga (lotes), inicio,
 * llegada, confirmacion de entrega y finalizacion.
 * <p>
 * Reglas transversales: no se modifican acuerdos comerciales ni sus cantidades comprometidas; no se transfiere
 * la propiedad; los hitos fisicos generan eventos de trazabilidad (nunca los puntos GPS).
 */
@Service
public class TransportOperationService {

    public static final String NOT_FOUND_CODE = "TRANSPORT_OPERATION_NOT_FOUND";
    public static final String INVALID_TRANSITION_CODE = "INVALID_TRANSPORT_TRANSITION";
    public static final String NOT_CARRIER_CODE = "NOT_TRANSPORT_CARRIER";
    public static final String NOT_PARTY_CODE = "NOT_TRANSPORT_PARTY";
    public static final String NOT_RECEIVER_CODE = "NOT_AUTHORIZED_RECEIVER";
    public static final String ALREADY_EXISTS_CODE = "TRANSPORT_OPERATION_ALREADY_EXISTS";
    static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(5);
    private static final int DEFAULT_TRACKING_INTERVAL = 30;

    private final TransportOperationRepository repository;
    private final DeliveryRepository deliveryRepository;
    private final LogisticsAgreementRepository logisticsAgreementRepository;
    private final CommercialAgreementRepository commercialAgreementRepository;
    private final ProductLotRepository lotRepository;
    private final LotEventRepository eventRepository;
    private final ParticipantService participantService;
    private final Clock clock;

    public TransportOperationService(TransportOperationRepository repository, DeliveryRepository deliveryRepository,
            LogisticsAgreementRepository logisticsAgreementRepository,
            CommercialAgreementRepository commercialAgreementRepository, ProductLotRepository lotRepository,
            LotEventRepository eventRepository, ParticipantService participantService, Clock clock) {
        this.repository = repository;
        this.deliveryRepository = deliveryRepository;
        this.logisticsAgreementRepository = logisticsAgreementRepository;
        this.commercialAgreementRepository = commercialAgreementRepository;
        this.lotRepository = lotRepository;
        this.eventRepository = eventRepository;
        this.participantService = participantService;
        this.clock = clock;
    }

    // ================================================================== creacion y preparacion

    /**
     * Crea la operacion (PENDING) para un acuerdo logistico ACTIVE. Solo una operacion no cancelada por acuerdo.
     * Si el acuerdo esta vinculado a un acuerdo comercial, la carga se precarga con sus lotes.
     */
    @Transactional
    public TransportOperationResponse create(UUID logisticsAgreementId, CreateTransportOperationRequest r) {
        LogisticsAgreement agreement = logisticsAgreementRepository.findByIdForUpdate(logisticsAgreementId)
                .orElseThrow(() -> new ResourceNotFoundException(CommercialAgreementService.NOT_FOUND_CODE,
                        "Acuerdo logistico no encontrado"));
        if (!agreement.getCarrierParticipantId().equals(r.participantId())) {
            throw new ForbiddenOperationException(NOT_CARRIER_CODE, "Solo el transportista del acuerdo puede crear la operacion");
        }
        if (agreement.getStatus() != AgreementStatus.ACTIVE) {
            throw new BusinessConflictException(CommercialAgreementService.NOT_ACTIVE_CODE,
                    "El acuerdo logistico no esta activo", List.of());
        }
        if (!repository.findByLogisticsAgreementIdAndStatusNot(logisticsAgreementId, TransportOperationStatus.CANCELLED)
                .isEmpty()) {
            throw new BusinessConflictException(ALREADY_EXISTS_CODE,
                    "El acuerdo ya tiene una operacion de transporte no cancelada", List.of());
        }
        ValidationErrors errors = new ValidationErrors();
        if (r.plannedPickupAt() != null && r.plannedDeliveryAt() != null
                && r.plannedDeliveryAt().isBefore(r.plannedPickupAt())) {
            errors.add("plannedDeliveryAt", "no puede ser anterior a plannedPickupAt");
        }
        errors.throwIfAny();
        Instant now = Instant.now(clock);
        TransportOperation op = new TransportOperation(agreement,
                r.trackingIntervalMinutes() == null ? DEFAULT_TRACKING_INTERVAL : r.trackingIntervalMinutes(),
                toInstant(r.plannedPickupAt()), toInstant(r.plannedDeliveryAt()), now);
        op = repository.save(op);
        List<TransportOperation.LotLine> prefill = prefillFromCommercialAgreement(op);
        if (!prefill.isEmpty()) {
            op.replaceLots(prefill);
        }
        repository.flush();
        return toResponse(op);
    }

    @Transactional
    public TransportOperationResponse assign(UUID id, AssignVehicleRequest r) {
        TransportOperation op = find(id);
        requireCarrier(op, r.participantId());
        requireStatus(op, Set.of(TransportOperationStatus.PENDING, TransportOperationStatus.ASSIGNED,
                TransportOperationStatus.READY), "asignar vehiculo");
        op.assignVehicle(r.vehicle().plate(), r.vehicle().vehicleType(), trim(r.vehicle().description()),
                trim(r.driverName()), Instant.now(clock));
        return toResponse(op);
    }

    /** Define (o confirma) la carga y deja la operacion lista (READY). Requiere vehiculo asignado y al menos un lote. */
    @Transactional
    public TransportOperationResponse prepare(UUID id, UUID participantId, List<CargoLotRequest> lots) {
        TransportOperation op = find(id);
        requireCarrier(op, participantId);
        requireStatus(op, Set.of(TransportOperationStatus.ASSIGNED, TransportOperationStatus.READY), "preparar");
        if (lots != null) {
            op.replaceLots(validateCargo(op, lots));
        }
        ValidationErrors errors = new ValidationErrors();
        if (op.getLots().isEmpty()) {
            errors.add("lots", "la carga debe incluir al menos un lote");
        }
        errors.throwIfAny();
        op.markReady(Instant.now(clock));
        repository.flush();
        return toResponse(op);
    }

    // ================================================================== hitos

    @Transactional
    public TransportOperationResponse start(UUID id, UUID participantId, OffsetDateTime occurredAt) {
        TransportOperation op = find(id);
        requireCarrier(op, participantId);
        requireStatus(op, Set.of(TransportOperationStatus.READY), "iniciar");
        Instant now = Instant.now(clock);
        Instant at = resolveTime(occurredAt, op.getReadyAt(), "occurredAt", now);
        op.start(at, now);
        for (TransportOperationLot l : op.getLots()) {
            eventRepository.save(LotEvent.system(l.getLotId(), LotEventType.DISPATCHED, at,
                    "Despachado para transporte desde " + op.getOriginDescription() + " ("
                            + plain(l.getQuantity()) + " " + l.getUnit() + ")", null)
                    .withLocation(new EventLocation(op.getOriginDescription(), null, null))
                    .withQuantity(l.getQuantity(), l.getUnit()).withRelatedOperation(op.getId()));
        }
        return toResponse(op);
    }

    @Transactional
    public TransportOperationResponse arrive(UUID id, UUID participantId, OffsetDateTime occurredAt) {
        TransportOperation op = find(id);
        requireCarrier(op, participantId);
        requireStatus(op, Set.of(TransportOperationStatus.IN_TRANSIT), "registrar la llegada");
        Instant now = Instant.now(clock);
        Instant at = resolveTime(occurredAt, op.getStartedAt(), "occurredAt", now);
        op.arrive(at, now);
        for (TransportOperationLot l : op.getLots()) {
            eventRepository.save(LotEvent.system(l.getLotId(), LotEventType.MOVED, at,
                    "Traslado de " + op.getOriginDescription() + " a " + op.getDestinationDescription(), null)
                    .withMovement(new EventLocation(op.getOriginDescription(), null, null),
                            new EventLocation(op.getDestinationDescription(), null, null))
                    .withQuantity(l.getQuantity(), l.getUnit()).withRelatedOperation(op.getId()));
        }
        return toResponse(op);
    }

    /**
     * Confirma la entrega. El receptor debe ser el contratante del transporte o el comprador del acuerdo comercial
     * vinculado. Lo entregado de cada lote no puede superar lo transportado.
     */
    @Transactional
    public DeliveryResponse confirmDelivery(UUID id, DeliveryRequest r) {
        TransportOperation op = find(id);
        requireStatus(op, Set.of(TransportOperationStatus.ARRIVED), "confirmar la entrega");
        participantService.requireActing(r.receiverParticipantId(), r.actingCapability(), ParticipantCapability.ANY,
                "receiverParticipantId");
        if (!authorizedReceivers(op).contains(r.receiverParticipantId())) {
            throw new ForbiddenOperationException(NOT_RECEIVER_CODE,
                    "El receptor debe ser quien contrato el transporte o el comprador del acuerdo comercial vinculado");
        }
        Instant now = Instant.now(clock);
        Instant at = resolveTime(r.deliveredAt(), op.getArrivedAt(), "deliveredAt", now);

        Map<UUID, TransportOperationLot> transported = new LinkedHashMap<>();
        op.getLots().forEach(l -> transported.put(l.getLotId(), l));
        Map<UUID, BigDecimal> delivered = new HashMap<>();
        ValidationErrors errors = new ValidationErrors();
        for (int i = 0; i < r.lots().size(); i++) {
            DeliveredLotRequest d = r.lots().get(i);
            TransportOperationLot t = transported.get(d.lotId());
            if (t == null) {
                errors.add("lots[" + i + "].lotId", "el lote no forma parte de la carga transportada");
            } else if (delivered.containsKey(d.lotId())) {
                errors.add("lots[" + i + "].lotId", "lote repetido");
            } else if (d.deliveredQuantity().compareTo(t.getQuantity()) > 0) {
                errors.add("lots[" + i + "].deliveredQuantity", "supera lo transportado (" + plain(t.getQuantity())
                        + " " + t.getUnit() + ")");
            } else {
                delivered.put(d.lotId(), d.deliveredQuantity());
            }
        }
        errors.throwIfAny();
        BigDecimal totalTransported = op.totalLotQuantity();
        BigDecimal totalDelivered = BigDecimal.ZERO;
        boolean allComplete = true;
        for (TransportOperationLot t : transported.values()) {
            BigDecimal q = delivered.getOrDefault(t.getLotId(), BigDecimal.ZERO);
            totalDelivered = totalDelivered.add(q);
            allComplete &= q.compareTo(t.getQuantity()) == 0;
        }
        String observations = trim(r.observations());
        validateReception(r.receptionStatus(), allComplete, totalDelivered, totalTransported, observations, errors);
        errors.throwIfAny();

        Delivery delivery = new Delivery(op.getId(), r.receiverParticipantId(), r.actingCapability(), at, now,
                r.receptionStatus(), observations);
        for (TransportOperationLot t : transported.values()) {
            delivery.addLot(t, delivered.getOrDefault(t.getLotId(), BigDecimal.ZERO));
        }
        delivery = deliveryRepository.save(delivery);
        op.markDelivered(at, now);

        EventLocation destination = new EventLocation(op.getDestinationDescription(), null, null);
        for (Delivery.DeliveryLot l : delivery.getLots()) {
            if (l.getDeliveredQuantity().signum() > 0) {
                eventRepository.save(LotEvent.system(l.getLotId(), LotEventType.DELIVERED, at,
                        "Entregado en " + op.getDestinationDescription() + " (" + plain(l.getDeliveredQuantity()) + " "
                                + l.getUnit() + ")", null)
                        .withLocation(destination).withQuantity(l.getDeliveredQuantity(), l.getUnit())
                        .withRelatedOperation(op.getId()));
            }
            if (l.getRejectedQuantity().signum() > 0) {
                eventRepository.save(LotEvent.system(l.getLotId(), LotEventType.DELIVERY_REJECTED, at,
                        "Cantidad no recibida en destino (" + plain(l.getRejectedQuantity()) + " " + l.getUnit() + ")"
                                + (observations == null ? "" : ": " + truncate(observations, 300)), null)
                        .withLocation(destination).withQuantity(l.getRejectedQuantity(), l.getUnit())
                        .withRelatedOperation(op.getId()).asPrivate());
            }
        }
        return DeliveryResponse.of(delivery);
    }

    @Transactional
    public TransportOperationResponse complete(UUID id, UUID participantId, OffsetDateTime occurredAt) {
        TransportOperation op = find(id);
        requireCarrier(op, participantId);
        requireStatus(op, Set.of(TransportOperationStatus.DELIVERED), "finalizar");
        Instant now = Instant.now(clock);
        op.complete(resolveTime(occurredAt, op.getDeliveredAt(), "occurredAt", now), now);
        return toResponse(op);
    }

    /** Cancelacion antes del inicio (transportista o contratante). No genera eventos: no hubo movimiento fisico. */
    @Transactional
    public TransportOperationResponse cancel(UUID id, UUID participantId, String reason) {
        TransportOperation op = find(id);
        if (!op.isCarrier(participantId) && !op.getShipperParticipantId().equals(participantId)) {
            throw new ForbiddenOperationException(NOT_PARTY_CODE, "Solo el transportista o el contratante pueden cancelar");
        }
        requireStatus(op, TransportOperationStatus.CANCELLABLE, "cancelar");
        op.cancel(trim(reason), Instant.now(clock));
        return toResponse(op);
    }

    // ================================================================== consulta

    @Transactional(readOnly = true)
    public TransportOperationResponse get(UUID id) {
        return toResponse(find(id));
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDelivery(UUID id) {
        find(id);
        return deliveryRepository.findByTransportOperationId(id).map(DeliveryResponse::of)
                .orElseThrow(() -> new ResourceNotFoundException("DELIVERY_NOT_FOUND", "La operacion aun no tiene entrega registrada"));
    }

    @Transactional(readOnly = true)
    public PageResponse<TransportOperationResponse> search(UUID participantId, TransportOperationStatus status,
            UUID logisticsAgreementId, UUID lotId, UUID rootLotId, int page, int size) {
        Specification<TransportOperation> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (participantId != null) {
                p.add(cb.or(cb.equal(root.get("carrierParticipantId"), participantId),
                        cb.equal(root.get("shipperParticipantId"), participantId)));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (logisticsAgreementId != null) {
                p.add(cb.equal(root.get("logisticsAgreementId"), logisticsAgreementId));
            }
            if (lotId != null || rootLotId != null) {
                Join<TransportOperation, TransportOperationLot> lots = root.join("lots");
                if (lotId != null) {
                    p.add(cb.equal(lots.get("lotId"), lotId));
                }
                if (rootLotId != null) {
                    p.add(cb.equal(lots.get("rootLotId"), rootLotId));
                }
                query.distinct(true);
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.from(repository.findAll(spec, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))),
                this::toResponse);
    }

    // ================================================================== carga (lotes)

    private List<TransportOperation.LotLine> prefillFromCommercialAgreement(TransportOperation op) {
        if (op.getRelatedCommercialAgreementId() == null) {
            return List.of();
        }
        CommercialAgreement ca = commercialAgreementRepository.findById(op.getRelatedCommercialAgreementId()).orElse(null);
        if (ca == null || ca.getStatus() != AgreementStatus.ACTIVE || ca.getLots().isEmpty() || ca.getUnit() != op.getUnit()) {
            return List.of();
        }
        BigDecimal total = ca.getLots().stream().map(CommercialAgreementLot::getQuantity).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        if (total.compareTo(op.getQuantity()) > 0) {
            return List.of(); // no cabe en el acuerdo logistico: la carga se define al preparar
        }
        List<CargoLotRequest> requested = ca.getLots().stream()
                .map(l -> new CargoLotRequest(l.getLotId(), l.getQuantity(), l.getUnit())).toList();
        try {
            return validateCargo(op, requested);
        } catch (BusinessValidationException | BusinessConflictException e) {
            return List.of(); // p. ej. ya transportado en otra operacion: la carga se define al preparar
        }
    }

    /**
     * Valida la carga: misma unidad, total <= cantidad acordada, lotes activos, y por lote: cantidad <= base menos
     * lo asignado a otras operaciones en curso. Base = lo comprometido en el acuerdo comercial vinculado o, si no
     * hay vinculo, la cantidad fisica del lote (disponible + comprometida; lo asignado a sublotes ya no esta en el
     * lote padre). Bloquea los lotes en orden de UUID.
     */
    private List<TransportOperation.LotLine> validateCargo(TransportOperation op, List<CargoLotRequest> requested) {
        ValidationErrors errors = new ValidationErrors();
        Set<UUID> seen = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < requested.size(); i++) {
            CargoLotRequest c = requested.get(i);
            if (!seen.add(c.lotId())) {
                errors.add("lots[" + i + "].lotId", "lote repetido");
            }
            if (c.unit() != op.getUnit()) {
                errors.add("lots[" + i + "].unit", "debe ser " + op.getUnit() + " (unidad del acuerdo logistico)");
            }
            total = total.add(c.quantity());
        }
        if (total.compareTo(op.getQuantity()) > 0) {
            errors.add("lots", "la carga (" + plain(total) + ") supera la cantidad acordada (" + plain(op.getQuantity())
                    + " " + op.getUnit() + ")");
        }
        errors.throwIfAny();

        Map<UUID, BigDecimal> commercialBase = null;
        if (op.getRelatedCommercialAgreementId() != null) {
            commercialBase = new HashMap<>();
            for (CommercialAgreementLot l : commercialAgreementRepository.findById(op.getRelatedCommercialAgreementId())
                    .map(CommercialAgreement::getLots).orElse(List.of())) {
                commercialBase.merge(l.getLotId(), l.getQuantity(), BigDecimal::add);
            }
        }
        Map<UUID, ProductLot> locked = new LinkedHashMap<>();
        requested.stream().map(CargoLotRequest::lotId).distinct().sorted(Comparator.naturalOrder())
                .forEach(lotId -> locked.put(lotId, lotRepository.findByIdForUpdate(lotId).orElseThrow(
                        () -> new ResourceNotFoundException(LotService.NOT_FOUND_CODE, "Lote no encontrado (lots)"))));
        UUID exclude = op.getId() == null ? new UUID(0, 0) : op.getId();
        List<ApiError.FieldErrorDetail> shortages = new ArrayList<>();
        List<TransportOperation.LotLine> lines = new ArrayList<>();
        for (int i = 0; i < requested.size(); i++) {
            CargoLotRequest c = requested.get(i);
            ProductLot lot = locked.get(c.lotId());
            if (lot.getTraceabilityStatus() != TraceabilityStatus.ACTIVE) {
                errors.add("lots[" + i + "].lotId", "el lote " + lot.getCode() + " no esta activo");
                continue;
            }
            if (lot.getUnit() != op.getUnit()) {
                errors.add("lots[" + i + "].unit", "el lote " + lot.getCode() + " se mide en " + lot.getUnit());
                continue;
            }
            BigDecimal base;
            if (commercialBase != null) {
                base = commercialBase.get(lot.getId());
                if (base == null) {
                    errors.add("lots[" + i + "].lotId", "el lote " + lot.getCode()
                            + " no forma parte del acuerdo comercial vinculado");
                    continue;
                }
            } else {
                base = lot.getAvailableQuantity().add(lot.getCommittedQuantity());
            }
            BigDecimal inOthers = repository.sumLotQuantityInOtherOperations(lot.getId(),
                    TransportOperationStatus.HOLDING_CARGO, exclude);
            BigDecimal free = base.subtract(inOthers);
            if (c.quantity().compareTo(free) > 0) {
                shortages.add(new ApiError.FieldErrorDetail("lots[" + i + "].quantity", "lote " + lot.getCode()
                        + ": disponible para transportar " + plain(free.max(BigDecimal.ZERO)) + " " + lot.getUnit()));
                continue;
            }
            String rootCode = lot.isOriginal() ? lot.getCode()
                    : lotRepository.findById(lot.getRootLotId()).map(ProductLot::getCode).orElse(null);
            lines.add(new TransportOperation.LotLine(lot, rootCode, c.quantity()));
        }
        errors.throwIfAny();
        if (!shortages.isEmpty()) {
            throw new BusinessConflictException(LotSubdivisionService.INSUFFICIENT_QUANTITY_CODE,
                    "La carga supera la cantidad disponible para transportar", shortages);
        }
        return lines;
    }

    // ================================================================== utilidades

    private TransportOperation find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Operacion de transporte no encontrada"));
    }

    /** Usado por los modulos de seguimiento y ambiente. */
    @Transactional(readOnly = true)
    public TransportOperation findForRead(UUID id) {
        return find(id);
    }

    private static void requireCarrier(TransportOperation op, UUID participantId) {
        if (!op.isCarrier(participantId)) {
            throw new ForbiddenOperationException(NOT_CARRIER_CODE, "Solo el transportista puede ejecutar esta accion");
        }
    }

    private static void requireStatus(TransportOperation op, Set<TransportOperationStatus> allowed, String action) {
        if (!op.isIn(allowed)) {
            throw new BusinessConflictException(INVALID_TRANSITION_CODE,
                    "No se puede " + action + " una operacion en estado " + op.getStatus() + " (permitido: " + allowed + ")",
                    List.of());
        }
    }

    private Set<UUID> authorizedReceivers(TransportOperation op) {
        Set<UUID> receivers = new HashSet<>();
        receivers.add(op.getShipperParticipantId());
        if (op.getRelatedCommercialAgreementId() != null) {
            commercialAgreementRepository.findById(op.getRelatedCommercialAgreementId())
                    .ifPresent(ca -> receivers.add(ca.getBuyerParticipantId()));
        }
        return receivers;
    }

    /** Instante del hito: por defecto ahora; no futuro (tolerancia) ni anterior al hito previo. */
    private static Instant resolveTime(OffsetDateTime requested, Instant notBefore, String field, Instant now) {
        Instant at = requested == null ? now : requested.toInstant();
        ValidationErrors errors = new ValidationErrors();
        if (at.isAfter(now.plus(MAX_CLOCK_SKEW))) {
            errors.add(field, "no puede estar en el futuro");
        }
        if (notBefore != null && at.isBefore(notBefore)) {
            errors.add(field, "no puede ser anterior al hito previo (" + notBefore + ")");
        }
        errors.throwIfAny();
        return at;
    }

    private static void validateReception(ReceptionStatus status, boolean allComplete, BigDecimal delivered,
            BigDecimal transported, String observations, ValidationErrors errors) {
        switch (status) {
            case ACCEPTED -> {
                if (!allComplete) {
                    errors.add("receptionStatus", "ACCEPTED exige recibir todo lo transportado; use PARTIAL o REJECTED");
                }
            }
            case ACCEPTED_WITH_OBSERVATIONS -> {
                if (!allComplete) {
                    errors.add("receptionStatus", "ACCEPTED_WITH_OBSERVATIONS exige recibir todo lo transportado");
                }
            }
            case PARTIAL -> {
                if (delivered.signum() == 0 || delivered.compareTo(transported) >= 0) {
                    errors.add("receptionStatus", "PARTIAL exige recibir mas de 0 y menos de lo transportado");
                }
            }
            case REJECTED -> {
                if (delivered.signum() != 0) {
                    errors.add("receptionStatus", "REJECTED exige cantidad entregada 0");
                }
            }
        }
        if (status != ReceptionStatus.ACCEPTED && observations == null) {
            errors.add("observations", "obligatorias con receptionStatus " + status);
        }
    }

    TransportOperationResponse toResponse(TransportOperation op) {
        List<CargoLotResponse> lots = op.getLots().stream().map(l -> new CargoLotResponse(l.getLotId(), l.getLotCode(),
                l.getParentLotId(), l.getRootLotId(), l.getRootLotCode(), l.getParentLotId() != null,
                Quantities.normalize(l.getQuantity()), l.getUnit())).toList();
        VehicleResponse vehicle = op.getVehiclePlate() == null ? null
                : new VehicleResponse(op.getVehiclePlate(), op.getVehicleType(), op.getVehicleDescription());
        return new TransportOperationResponse(op.getId(), op.getLogisticsAgreementId(),
                op.getRelatedCommercialAgreementId(), op.getCarrierParticipantId(), op.getShipperParticipantId(),
                op.getStatus(), allowedActions(op.getStatus()), op.getCargoDescription(),
                Quantities.normalize(op.getQuantity()), op.getUnit(), op.getOriginDescription(),
                op.getDestinationDescription(), op.getPlannedPickupAt(), op.getPlannedDeliveryAt(),
                op.getTrackingIntervalMinutes(), vehicle, op.getDriverName(), lots, op.getAssignedAt(), op.getReadyAt(),
                op.getStartedAt(), op.getArrivedAt(), op.getDeliveredAt(), op.getCompletedAt(), op.getCancelledAt(),
                op.getCancelReason(), op.getCreatedAt(), op.getUpdatedAt());
    }

    private static List<String> allowedActions(TransportOperationStatus s) {
        return switch (s) {
            case PENDING -> List.of("ASSIGN", "CANCEL");
            case ASSIGNED -> List.of("ASSIGN", "PREPARE", "CANCEL");
            case READY -> List.of("ASSIGN", "PREPARE", "START", "CANCEL");
            case IN_TRANSIT -> List.of("REPORT_TRACKING", "REPORT_OBSERVATION", "ARRIVE");
            case ARRIVED -> List.of("REPORT_OBSERVATION", "CONFIRM_DELIVERY");
            case DELIVERED -> List.of("COMPLETE");
            case COMPLETED, CANCELLED -> List.of();
        };
    }

    private static Instant toInstant(OffsetDateTime t) {
        return t == null ? null : t.toInstant();
    }

    private static String plain(BigDecimal v) {
        return Quantities.normalize(v).toPlainString();
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
