package site.clikplus.App_AgroRuta.traceability.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.ApiError;
import site.clikplus.App_AgroRuta.common.error.BusinessValidationException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.repository.ProductLotRepository;
import site.clikplus.App_AgroRuta.lots.service.LotService;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationRequest;
import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventType;
import site.clikplus.App_AgroRuta.traceability.repository.LotEventRepository;
import site.clikplus.App_AgroRuta.traceability.web.dto.CreateLotEventRequest;
import site.clikplus.App_AgroRuta.traceability.web.dto.CreateMovementRequest;

/** Registro de eventos de usuario y movimientos de un lote. Los eventos nunca se editan ni se borran. */
@Service
public class LotEventService {

    /** Tolerancia ante relojes de dispositivos ligeramente adelantados. */
    static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(5);

    private final LotEventRepository eventRepository;
    private final ProductLotRepository lotRepository;
    private final Clock clock;

    public LotEventService(LotEventRepository eventRepository, ProductLotRepository lotRepository, Clock clock) {
        this.eventRepository = eventRepository;
        this.lotRepository = lotRepository;
        this.clock = clock;
    }

    /** Resultado: el evento registrado y el codigo de su lote. */
    public record RecordedEvent(LotEvent event, String lotCode) {
    }

    @Transactional
    public RecordedEvent registerEvent(UUID lotId, CreateLotEventRequest request) {
        ProductLot lot = findLot(lotId);
        Instant now = Instant.now(clock);
        Instant occurredAt = request.occurredAt().toInstant();
        List<ApiError.FieldErrorDetail> errors = new ArrayList<>();

        LotEventType type = request.eventType();
        if (type.registration() == LotEventType.Registration.MOVEMENT) {
            errors.add(detail("eventType", "los movimientos se registran en POST /api/v1/lots/{id}/movements"));
        } else if (type.registration() != LotEventType.Registration.USER) {
            errors.add(detail("eventType", "el tipo " + type + " no se puede registrar manualmente"));
        }
        validateOccurredAt(lot, occurredAt, now, errors);
        if ((request.quantity() == null) != (request.unit() == null)) {
            errors.add(detail("quantity", "quantity y unit deben enviarse juntos"));
        }
        if (request.location() != null && request.location().hasIncompleteCoordinates()) {
            errors.add(detail("location", "latitude y longitude deben enviarse juntas"));
        }
        if (type == LotEventType.CORRECTION_RECORDED) {
            if (request.correctsEventId() == null) {
                errors.add(detail("correctsEventId", "obligatorio para CORRECTION_RECORDED"));
            } else if (eventRepository.findByIdAndLotId(request.correctsEventId(), lotId).isEmpty()) {
                errors.add(detail("correctsEventId", "no existe un evento con ese id en este lote"));
            }
        } else if (request.correctsEventId() != null) {
            errors.add(detail("correctsEventId", "solo se admite con eventType CORRECTION_RECORDED"));
        }
        throwIfAny(errors);

        LotEvent event = LotEvent.user(lotId, type, occurredAt, now, request.description().trim(),
                request.publicVisible() == null || request.publicVisible(), trimToNull(request.actorName()))
                .withLocation(request.location() == null ? null : request.location().toEventLocation())
                .withQuantity(request.quantity(), request.unit())
                .withRelatedEvent(request.correctsEventId());
        lot.touch(now);
        return new RecordedEvent(eventRepository.save(event), lot.getCode());
    }

    @Transactional
    public RecordedEvent registerMovement(UUID lotId, CreateMovementRequest request) {
        ProductLot lot = findLot(lotId);
        Instant now = Instant.now(clock);
        Instant occurredAt = request.occurredAt().toInstant();
        List<ApiError.FieldErrorDetail> errors = new ArrayList<>();

        validateOccurredAt(lot, occurredAt, now, errors);
        LocationRequest origin = request.origin();
        LocationRequest destination = request.destination();
        if (origin.hasIncompleteCoordinates()) {
            errors.add(detail("origin", "latitude y longitude deben enviarse juntas"));
        }
        if (destination.hasIncompleteCoordinates()) {
            errors.add(detail("destination", "latitude y longitude deben enviarse juntas"));
        }
        if (origin.description().trim().equalsIgnoreCase(destination.description().trim())) {
            errors.add(detail("destination", "el destino debe ser distinto del origen"));
        }
        throwIfAny(errors);

        String description = request.description() == null || request.description().isBlank()
                ? "Traslado de " + origin.description().trim() + " a " + destination.description().trim()
                : request.description().trim();
        if (description.length() > 500) {
            description = description.substring(0, 500);
        }
        LotEvent event = LotEvent.user(lotId, LotEventType.MOVED, occurredAt, now, description,
                request.publicVisible() == null || request.publicVisible(), trimToNull(request.actorName()))
                .withMovement(origin.toEventLocation(), destination.toEventLocation());
        lot.touch(now);
        return new RecordedEvent(eventRepository.save(event), lot.getCode());
    }

    @Transactional(readOnly = true)
    public List<RecordedEvent> movements(UUID lotId) {
        ProductLot lot = findLot(lotId);
        return eventRepository.findByLotIdAndEventTypeOrderByOccurredAtAscRecordedAtAsc(lotId, LotEventType.MOVED)
                .stream().map(e -> new RecordedEvent(e, lot.getCode())).toList();
    }

    private ProductLot findLot(UUID lotId) {
        return lotRepository.findById(lotId)
                .orElseThrow(() -> new ResourceNotFoundException(LotService.NOT_FOUND_CODE, "Lote no encontrado"));
    }

    /**
     * occurredAt no puede estar en el futuro. En un sublote, tampoco puede ser anterior a su creacion por
     * division: lo previo pertenece a la historia del lote padre.
     */
    private static void validateOccurredAt(ProductLot lot, Instant occurredAt, Instant now,
            List<ApiError.FieldErrorDetail> errors) {
        if (occurredAt.isAfter(now.plus(MAX_CLOCK_SKEW))) {
            errors.add(detail("occurredAt", "no puede estar en el futuro"));
        }
        if (!lot.isOriginal() && occurredAt.isBefore(lot.getCreatedAt())) {
            errors.add(detail("occurredAt",
                    "en un sublote no puede ser anterior a su creacion por division (" + lot.getCreatedAt() + ")"));
        }
    }

    private static ApiError.FieldErrorDetail detail(String field, String message) {
        return new ApiError.FieldErrorDetail(field, message);
    }

    private static void throwIfAny(List<ApiError.FieldErrorDetail> errors) {
        if (!errors.isEmpty()) {
            throw new BusinessValidationException("La solicitud contiene datos invalidos", errors);
        }
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
