package site.clikplus.App_AgroRuta.environment.web;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import site.clikplus.App_AgroRuta.common.web.BatchResult;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.environment.domain.EnvironmentalVariable;
import site.clikplus.App_AgroRuta.environment.domain.MeasurementScope;
import site.clikplus.App_AgroRuta.environment.domain.MeasurementSource;
import site.clikplus.App_AgroRuta.environment.service.EnvironmentalObservationService;
import site.clikplus.App_AgroRuta.environment.web.dto.EnvironmentDtos.ObservationBatchRequest;
import site.clikplus.App_AgroRuta.environment.web.dto.EnvironmentDtos.ObservationResponse;

/** Observaciones ambientales del transporte. */
@RestController
@RequestMapping("/api/v1/transport-operations/{operationId}/environmental-observations")
public class EnvironmentalObservationController {

    private final EnvironmentalObservationService service;

    public EnvironmentalObservationController(EnvironmentalObservationService service) {
        this.service = service;
    }

    @PostMapping
    public BatchResult record(@PathVariable UUID operationId, @Valid @RequestBody ObservationBatchRequest request) {
        return service.record(operationId, request.observations());
    }

    @GetMapping
    public PageResponse<ObservationResponse> list(@PathVariable UUID operationId,
            @RequestParam(required = false) EnvironmentalVariable variable,
            @RequestParam(required = false) MeasurementSource sourceType,
            @RequestParam(required = false) MeasurementScope scope,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return service.list(operationId, variable, sourceType, scope, from, to, page, size);
    }
}
