package site.clikplus.App_AgroRuta.tracking.web;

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
import site.clikplus.App_AgroRuta.tracking.service.TrackingService;
import site.clikplus.App_AgroRuta.tracking.web.dto.TrackingDtos.TrackingBatchRequest;
import site.clikplus.App_AgroRuta.tracking.web.dto.TrackingDtos.TrackingPointResponse;

/** Seguimiento GPS periodico por REST (un punto o un lote de puntos acumulados offline). */
@RestController
@RequestMapping("/api/v1/transport-operations/{operationId}/tracking-points")
public class TrackingController {

    private final TrackingService service;

    public TrackingController(TrackingService service) {
        this.service = service;
    }

    @PostMapping
    public BatchResult record(@PathVariable UUID operationId, @Valid @RequestBody TrackingBatchRequest request) {
        return service.record(operationId, request.points());
    }

    @GetMapping("/latest")
    public TrackingPointResponse latest(@PathVariable UUID operationId) {
        return service.latest(operationId);
    }

    /** Historial por instante de captura; {@code from}/{@code to} opcionales (ISO-8601 con offset). */
    @GetMapping
    public PageResponse<TrackingPointResponse> history(@PathVariable UUID operationId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return service.history(operationId, from, to, page, size);
    }
}
