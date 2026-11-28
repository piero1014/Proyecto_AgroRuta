package site.clikplus.App_AgroRuta.traceability.web;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import site.clikplus.App_AgroRuta.lots.service.LotService;
import site.clikplus.App_AgroRuta.traceability.service.LotEventService;
import site.clikplus.App_AgroRuta.traceability.service.LotHistoryService;
import site.clikplus.App_AgroRuta.traceability.web.dto.CreateLotEventRequest;
import site.clikplus.App_AgroRuta.traceability.web.dto.CreateMovementRequest;
import site.clikplus.App_AgroRuta.traceability.web.dto.LotEventResponse;

/**
 * API operativa de historial: eventos y movimientos de un lote.
 * ATENCION: sin autenticacion todavia (igual que el resto de /api/v1/lots).
 */
@RestController
@RequestMapping("/api/v1/lots/{lotId}")
public class LotTraceabilityController {

    private final LotEventService eventService;
    private final LotHistoryService historyService;
    private final LotService lotService;

    public LotTraceabilityController(LotEventService eventService, LotHistoryService historyService,
            LotService lotService) {
        this.eventService = eventService;
        this.historyService = historyService;
        this.lotService = lotService;
    }

    @PostMapping("/events")
    public ResponseEntity<LotEventResponse> registerEvent(@PathVariable UUID lotId,
            @Valid @RequestBody CreateLotEventRequest request) {
        LotEventService.RecordedEvent recorded = eventService.registerEvent(lotId, request);
        return created(lotId, recorded);
    }

    /**
     * Historial cronologico. Con {@code includeAncestors=true}, un sublote incluye los eventos de sus
     * ancestros hasta el momento de la division que lo origino.
     */
    @GetMapping("/events")
    public List<LotEventResponse> history(@PathVariable UUID lotId,
            @RequestParam(defaultValue = "false") boolean includeAncestors) {
        return historyService.history(lotService.getById(lotId), includeAncestors).stream()
                .map(e -> LotEventResponse.of(e.event(), e.lotCode()))
                .toList();
    }

    @PostMapping("/movements")
    public ResponseEntity<LotEventResponse> registerMovement(@PathVariable UUID lotId,
            @Valid @RequestBody CreateMovementRequest request) {
        LotEventService.RecordedEvent recorded = eventService.registerMovement(lotId, request);
        return created(lotId, recorded);
    }

    @GetMapping("/movements")
    public List<LotEventResponse> movements(@PathVariable UUID lotId) {
        return eventService.movements(lotId).stream()
                .map(e -> LotEventResponse.of(e.event(), e.lotCode()))
                .toList();
    }

    private static ResponseEntity<LotEventResponse> created(UUID lotId, LotEventService.RecordedEvent recorded) {
        LotEventResponse body = LotEventResponse.of(recorded.event(), recorded.lotCode());
        return ResponseEntity.created(URI.create("/api/v1/lots/" + lotId + "/events/" + body.id())).body(body);
    }
}
