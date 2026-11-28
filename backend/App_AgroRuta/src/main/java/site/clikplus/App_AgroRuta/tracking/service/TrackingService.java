package site.clikplus.App_AgroRuta.tracking.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.web.BatchResult;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.tracking.domain.TrackingPoint;
import site.clikplus.App_AgroRuta.tracking.domain.TrackingSource;
import site.clikplus.App_AgroRuta.tracking.repository.TrackingPointRepository;
import site.clikplus.App_AgroRuta.tracking.web.dto.TrackingDtos.TrackingPointRequest;
import site.clikplus.App_AgroRuta.tracking.web.dto.TrackingDtos.TrackingPointResponse;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperation;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperationStatus;
import site.clikplus.App_AgroRuta.transport.service.TransportOperationService;

/**
 * Registro y consulta de posiciones GPS por REST (incluida la sincronizacion offline por lotes). Los puntos no
 * generan eventos de trazabilidad ni modifican cantidades.
 */
import site.clikplus.App_AgroRuta.security.service.CurrentActor;

@Service
public class TrackingService {

    public static final String NOT_ACTIVE_CODE = "TRACKING_NOT_ACTIVE";
    static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(5);
    private static final double MAX_ACCURACY_METERS = 100_000;
    /** 100 m/s = 360 km/h: valores mayores se consideran error del dispositivo. */
    private static final double MAX_SPEED_MPS = 100;

    private final TrackingPointRepository repository;
    private final TransportOperationService operationService;
    private final Clock clock;
    private final CurrentActor currentActor;

    public TrackingService(TrackingPointRepository repository, TransportOperationService operationService, Clock clock,
            CurrentActor currentActor) {
        this.repository = repository;
        this.operationService = operationService;
        this.clock = clock;
        this.currentActor = currentActor;
    }

    /**
     * Acepta puntos en cualquier orden. La operacion debe haber iniciado (IN_TRANSIT o posterior: se aceptan puntos
     * sincronizados tarde) y cada punto debe estar entre el inicio y la llegada.
     */
    @Transactional
    public BatchResult record(UUID operationId, List<TrackingPointRequest> points) {
        TransportOperation op = operationService.findForRead(operationId);
        currentActor.requireParticipantIfOperator(op.getCarrierParticipantId(), TransportOperationService.NOT_CARRIER_CODE,
                "Solo el transportista de la operacion puede enviar estos registros");
        if (!op.isIn(TransportOperationStatus.STARTED)) {
            throw new BusinessConflictException(NOT_ACTIVE_CODE,
                    "El seguimiento solo se acepta para transportes iniciados (estado actual " + op.getStatus() + ")",
                    List.of());
        }
        Instant now = Instant.now(clock);
        Set<UUID> requestedIds = new HashSet<>();
        points.stream().map(TrackingPointRequest::clientPointId).filter(java.util.Objects::nonNull).forEach(requestedIds::add);
        Set<UUID> existing = requestedIds.isEmpty() ? Set.of()
                : new HashSet<>(repository.findExistingClientIds(operationId, requestedIds));

        List<BatchResult.RejectedItem> rejected = new ArrayList<>();
        List<TrackingPoint> toSave = new ArrayList<>();
        Set<UUID> seenInBatch = new HashSet<>();
        int duplicates = 0;
        for (int i = 0; i < points.size(); i++) {
            TrackingPointRequest p = points.get(i);
            if (p == null) {
                rejected.add(new BatchResult.RejectedItem(i, null, "points[" + i + "]", "punto vacio"));
                continue;
            }
            if (p.clientPointId() != null && (existing.contains(p.clientPointId()) || !seenInBatch.add(p.clientPointId()))) {
                duplicates++;
                continue;
            }
            String error = validate(p, op, now);
            if (error != null) {
                int sep = error.indexOf(':');
                rejected.add(new BatchResult.RejectedItem(i, p.clientPointId(), error.substring(0, sep),
                        error.substring(sep + 1).trim()));
                continue;
            }
            toSave.add(new TrackingPoint(operationId, p.clientPointId(), p.capturedAt().toInstant(), now, p.latitude(),
                    p.longitude(), p.gpsAccuracyMeters(), p.speed(), p.source(), trim(p.deviceReference())));
        }
        repository.saveAll(toSave);
        return new BatchResult(points.size(), toSave.size(), duplicates, rejected);
    }

    /** Devuelve "campo: mensaje" o null si el punto es valido. */
    private static String validate(TrackingPointRequest p, TransportOperation op, Instant now) {
        if (p.latitude() == null || p.latitude() < -90 || p.latitude() > 90) {
            return "latitude: obligatoria, entre -90 y 90";
        }
        if (p.longitude() == null || p.longitude() < -180 || p.longitude() > 180) {
            return "longitude: obligatoria, entre -180 y 180";
        }
        if (p.capturedAt() == null) {
            return "capturedAt: obligatorio (ISO-8601 con offset)";
        }
        Instant captured = p.capturedAt().toInstant();
        if (captured.isAfter(now.plus(MAX_CLOCK_SKEW))) {
            return "capturedAt: no puede estar en el futuro";
        }
        if (!op.trackingWindowContains(captured)) {
            return "capturedAt: fuera del periodo del transporte (inicio " + op.getStartedAt()
                    + (op.getArrivedAt() == null ? "" : ", llegada " + op.getArrivedAt()) + ")";
        }
        if (p.source() == null) {
            return "source: obligatoria (DEVICE_GPS, DEVICE_NETWORK, MANUAL_ENTRY)";
        }
        if (p.source() != TrackingSource.MANUAL_ENTRY && p.gpsAccuracyMeters() == null) {
            return "gpsAccuracyMeters: obligatoria para fuentes del dispositivo";
        }
        if (p.gpsAccuracyMeters() != null && (p.gpsAccuracyMeters() < 0 || p.gpsAccuracyMeters() > MAX_ACCURACY_METERS)) {
            return "gpsAccuracyMeters: debe estar entre 0 y " + (long) MAX_ACCURACY_METERS;
        }
        if (p.speed() != null && (p.speed() < 0 || p.speed() > MAX_SPEED_MPS)) {
            return "speed: en m/s, entre 0 y " + (long) MAX_SPEED_MPS;
        }
        if (p.deviceReference() != null && p.deviceReference().length() > 100) {
            return "deviceReference: maximo 100 caracteres";
        }
        return null;
    }

    @Transactional(readOnly = true)
    public TrackingPointResponse latest(UUID operationId) {
        operationService.findForRead(operationId);
        return repository.findFirstByTransportOperationIdOrderByCapturedAtDescReceivedAtDesc(operationId)
                .map(TrackingPointResponse::of)
                .orElseThrow(() -> new ResourceNotFoundException("TRACKING_POINT_NOT_FOUND",
                        "La operacion aun no tiene posiciones registradas"));
    }

    /** Historial ordenado por instante de captura, con intervalo opcional [from, to] (inclusive). */
    @Transactional(readOnly = true)
    public PageResponse<TrackingPointResponse> history(UUID operationId, OffsetDateTime from, OffsetDateTime to,
            int page, int size) {
        operationService.findForRead(operationId);
        if (from != null && to != null && to.isBefore(from)) {
            new ValidationErrors().add("to", "no puede ser anterior a from").throwIfAny();
        }
        Specification<TrackingPoint> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("transportOperationId"), operationId));
            if (from != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("capturedAt"), from.toInstant()));
            }
            if (to != null) {
                p.add(cb.lessThanOrEqualTo(root.get("capturedAt"), to.toInstant()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.from(repository.findAll(spec, Paging.of(page, size,
                Sort.by(Sort.Direction.ASC, "capturedAt").and(Sort.by(Sort.Direction.ASC, "receivedAt")))),
                TrackingPointResponse::of);
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
