package site.clikplus.App_AgroRuta.environment.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.web.BatchResult;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.environment.domain.EnvironmentalObservation;
import site.clikplus.App_AgroRuta.environment.domain.EnvironmentalVariable;
import site.clikplus.App_AgroRuta.environment.domain.MeasurementScope;
import site.clikplus.App_AgroRuta.environment.domain.MeasurementSource;
import site.clikplus.App_AgroRuta.environment.repository.EnvironmentalObservationRepository;
import site.clikplus.App_AgroRuta.environment.web.dto.EnvironmentDtos.ObservationRequest;
import site.clikplus.App_AgroRuta.environment.web.dto.EnvironmentDtos.ObservationResponse;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperation;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperationStatus;
import site.clikplus.App_AgroRuta.transport.service.TransportOperationService;

/**
 * Observaciones ambientales del transporte. Distingue sensores fisicos y lecturas manuales de estimaciones
 * meteorologicas; nunca acepta la temperatura del telefono ni presenta un dato como temperatura del producto.
 */
import site.clikplus.App_AgroRuta.security.service.CurrentActor;

@Service
public class EnvironmentalObservationService {

    public static final String NOT_ACTIVE_CODE = "OBSERVATIONS_NOT_ACTIVE";
    static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(5);

    private final EnvironmentalObservationRepository repository;
    private final TransportOperationService operationService;
    private final Clock clock;
    private final CurrentActor currentActor;

    public EnvironmentalObservationService(EnvironmentalObservationRepository repository,
            TransportOperationService operationService, Clock clock,
            CurrentActor currentActor) {
        this.repository = repository;
        this.operationService = operationService;
        this.clock = clock;
        this.currentActor = currentActor;
    }

    @Transactional
    public BatchResult record(UUID operationId, List<ObservationRequest> observations) {
        TransportOperation op = operationService.findForRead(operationId);
        currentActor.requireParticipantIfOperator(op.getCarrierParticipantId(), TransportOperationService.NOT_CARRIER_CODE,
                "Solo el transportista de la operacion puede enviar estos registros");
        if (!op.isIn(TransportOperationStatus.STARTED)) {
            throw new BusinessConflictException(NOT_ACTIVE_CODE,
                    "Las observaciones solo se aceptan para transportes iniciados (estado actual " + op.getStatus() + ")",
                    List.of());
        }
        Instant now = Instant.now(clock);
        Set<UUID> requested = new HashSet<>();
        observations.stream().filter(Objects::nonNull).map(ObservationRequest::clientObservationId)
                .filter(Objects::nonNull).forEach(requested::add);
        Set<UUID> existing = requested.isEmpty() ? Set.of()
                : new HashSet<>(repository.findExistingClientIds(operationId, requested));
        Set<UUID> seen = new HashSet<>();
        List<BatchResult.RejectedItem> rejected = new ArrayList<>();
        List<EnvironmentalObservation> toSave = new ArrayList<>();
        int duplicates = 0;
        for (int i = 0; i < observations.size(); i++) {
            ObservationRequest o = observations.get(i);
            if (o == null) {
                rejected.add(new BatchResult.RejectedItem(i, null, "observations[" + i + "]", "observacion vacia"));
                continue;
            }
            UUID clientId = o.clientObservationId();
            if (clientId != null && (existing.contains(clientId) || !seen.add(clientId))) {
                duplicates++;
                continue;
            }
            String[] error = validate(o, op, now);
            if (error != null) {
                rejected.add(new BatchResult.RejectedItem(i, clientId, error[0], error[1]));
                continue;
            }
            toSave.add(new EnvironmentalObservation(operationId, clientId, o.variable(), o.value(), o.scope(),
                    o.sourceType(), trim(o.sensorReference()), trim(o.provider()), o.capturedAt().toInstant(), now,
                    o.latitude(), o.longitude()));
        }
        repository.saveAll(toSave);
        return new BatchResult(observations.size(), toSave.size(), duplicates, rejected);
    }

    private static String[] validate(ObservationRequest o, TransportOperation op, Instant now) {
        if (o.variable() == null) {
            return err("variable", "obligatoria (AIR_TEMPERATURE, RELATIVE_HUMIDITY)");
        }
        if (o.value() == null) {
            return err("value", "obligatorio");
        }
        if (o.unit() != o.variable().unit()) {
            return err("unit", "para " + o.variable() + " debe ser " + o.variable().unit());
        }
        if (o.value().compareTo(o.variable().min()) < 0 || o.value().compareTo(o.variable().max()) > 0) {
            return err("value", "fuera de rango para " + o.variable() + " [" + o.variable().min() + ", "
                    + o.variable().max() + "]");
        }
        if (o.value().scale() > 2) {
            return err("value", "maximo 2 decimales");
        }
        if (o.scope() == null) {
            return err("scope", "obligatorio (OUTDOOR_AMBIENT, CARGO_COMPARTMENT)");
        }
        if (o.sourceType() == null) {
            return err("sourceType", "obligatoria (PHYSICAL_SENSOR, MANUAL_READING, WEATHER_ESTIMATE)");
        }
        switch (o.sourceType()) {
            case PHYSICAL_SENSOR -> {
                if (isBlank(o.sensorReference())) {
                    return err("sensorReference", "obligatoria para PHYSICAL_SENSOR");
                }
            }
            case WEATHER_ESTIMATE -> {
                if (isBlank(o.provider())) {
                    return err("provider", "obligatorio para WEATHER_ESTIMATE");
                }
                if (o.scope() != MeasurementScope.OUTDOOR_AMBIENT) {
                    return err("scope", "una estimacion meteorologica solo describe el ambiente exterior (OUTDOOR_AMBIENT)");
                }
                if (!isBlank(o.sensorReference())) {
                    return err("sensorReference", "no aplica a WEATHER_ESTIMATE");
                }
            }
            case MANUAL_READING -> {
                // instrumento opcional en sensorReference
            }
        }
        if (o.scope() == MeasurementScope.CARGO_COMPARTMENT && o.sourceType() == MeasurementSource.WEATHER_ESTIMATE) {
            return err("scope", "el compartimento de carga requiere un dato medido");
        }
        if ((o.latitude() == null) != (o.longitude() == null)) {
            return err("latitude", "latitude y longitude deben enviarse juntas");
        }
        if (o.latitude() != null && (o.latitude() < -90 || o.latitude() > 90 || o.longitude() < -180
                || o.longitude() > 180)) {
            return err("latitude", "coordenadas fuera de rango");
        }
        if ((o.sensorReference() != null && o.sensorReference().length() > 100)
                || (o.provider() != null && o.provider().length() > 100)) {
            return err("sensorReference", "sensorReference/provider: maximo 100 caracteres");
        }
        if (o.capturedAt() == null) {
            return err("capturedAt", "obligatorio (ISO-8601 con offset)");
        }
        Instant captured = o.capturedAt().toInstant();
        if (captured.isAfter(now.plus(MAX_CLOCK_SKEW))) {
            return err("capturedAt", "no puede estar en el futuro");
        }
        if (!op.observationWindowContains(captured)) {
            return err("capturedAt", "fuera del periodo del transporte (inicio " + op.getStartedAt()
                    + (op.getDeliveredAt() == null ? "" : ", entrega " + op.getDeliveredAt()) + ")");
        }
        return null;
    }

    @Transactional(readOnly = true)
    public PageResponse<ObservationResponse> list(UUID operationId, EnvironmentalVariable variable,
            MeasurementSource sourceType, MeasurementScope scope, OffsetDateTime from, OffsetDateTime to, int page,
            int size) {
        operationService.findForRead(operationId);
        if (from != null && to != null && to.isBefore(from)) {
            new ValidationErrors().add("to", "no puede ser anterior a from").throwIfAny();
        }
        Specification<EnvironmentalObservation> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("transportOperationId"), operationId));
            if (variable != null) {
                p.add(cb.equal(root.get("variable"), variable));
            }
            if (sourceType != null) {
                p.add(cb.equal(root.get("sourceType"), sourceType));
            }
            if (scope != null) {
                p.add(cb.equal(root.get("scope"), scope));
            }
            if (from != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("capturedAt"), from.toInstant()));
            }
            if (to != null) {
                p.add(cb.lessThanOrEqualTo(root.get("capturedAt"), to.toInstant()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.from(repository.findAll(spec, Paging.of(page, size, Sort.by(Sort.Direction.ASC, "capturedAt"))),
                ObservationResponse::of);
    }

    private static String[] err(String field, String message) {
        return new String[] { field, message };
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String trim(String s) {
        return isBlank(s) ? null : s.trim();
    }
}
