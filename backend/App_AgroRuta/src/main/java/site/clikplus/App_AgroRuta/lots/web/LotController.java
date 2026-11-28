package site.clikplus.App_AgroRuta.lots.web;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.service.LotGenealogyService;
import site.clikplus.App_AgroRuta.lots.service.LotService;
import site.clikplus.App_AgroRuta.lots.service.LotSubdivisionService;
import site.clikplus.App_AgroRuta.lots.web.dto.CreateLotRequest;
import site.clikplus.App_AgroRuta.lots.web.dto.GenealogyResponse;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationResponse;
import site.clikplus.App_AgroRuta.lots.web.dto.LotResponse;
import site.clikplus.App_AgroRuta.lots.web.dto.LotSummaryResponse;
import site.clikplus.App_AgroRuta.lots.web.dto.SubdivideLotRequest;
import site.clikplus.App_AgroRuta.lots.web.dto.SubdivisionResponse;

/**
 * API operativa de lotes. ATENCION: todavia no hay autenticacion (fuera del alcance aprobado);
 * estos endpoints deben protegerse antes de cualquier despliegue real.
 */
@RestController
@RequestMapping("/api/v1/lots")
public class LotController {

    private final LotService lotService;
    private final LotSubdivisionService subdivisionService;
    private final LotGenealogyService genealogyService;

    public LotController(LotService lotService, LotSubdivisionService subdivisionService,
            LotGenealogyService genealogyService) {
        this.lotService = lotService;
        this.subdivisionService = subdivisionService;
        this.genealogyService = genealogyService;
    }

    @PostMapping
    public ResponseEntity<LotResponse> create(@Valid @RequestBody CreateLotRequest request) {
        LotService.CreatedLot created = lotService.create(request);
        LotResponse body = toResponse(created.lot(), created.publicTraceabilityUrl());
        return ResponseEntity.created(URI.create("/api/v1/lots/" + body.id())).body(body);
    }

    @GetMapping("/{id}")
    public LotResponse getById(@PathVariable UUID id) {
        ProductLot lot = lotService.getById(id);
        return toResponse(lot, lotService.activePublicUrl(id));
    }

    @GetMapping
    public PageResponse<LotSummaryResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(lotService.list(page, size), LotController::toSummary);
    }

    /** Divide el lote en 2 o mas sublotes. 409 INSUFFICIENT_AVAILABLE_QUANTITY si la suma supera el disponible. */
    @PostMapping("/{id}/subdivisions")
    public ResponseEntity<SubdivisionResponse> subdivide(@PathVariable UUID id,
            @Valid @RequestBody SubdivideLotRequest request) {
        LotSubdivisionService.SubdivisionResult result = subdivisionService.subdivide(id, request);
        SubdivisionResponse body = new SubdivisionResponse(
                result.subdivisionEvent().getId(),
                toResponse(result.parent(), lotService.activePublicUrl(id)),
                result.subLots().stream().map(c -> toResponse(c.lot(), c.publicTraceabilityUrl())).toList());
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @GetMapping("/{id}/genealogy")
    public GenealogyResponse genealogy(@PathVariable UUID id) {
        return genealogyService.genealogy(id);
    }

    private static LotResponse toResponse(ProductLot lot, String publicUrl) {
        return new LotResponse(
                lot.getId(),
                lot.getCode(),
                lot.getProductType(),
                lot.getVariety(),
                Quantities.normalize(lot.getQuantity()),
                lot.getUnit(),
                new LocationResponse(lot.getLocationDescription(), lot.getLatitude(), lot.getLongitude()),
                lot.getProducerName(),
                lot.getProductionDate(),
                lot.getHarvestDate(),
                lot.getCreatedAt(),
                lot.getParentLotId(),
                lot.getTraceabilityStatus(),
                publicUrl,
                Quantities.normalize(lot.getAvailableQuantity()),
                lot.getRootLotId(),
                Quantities.normalize(lot.getCommittedQuantity()),
                lot.getRegisteredByParticipantId());
    }

    private static LotSummaryResponse toSummary(ProductLot lot) {
        return new LotSummaryResponse(
                lot.getId(),
                lot.getCode(),
                lot.getProductType(),
                lot.getVariety(),
                Quantities.normalize(lot.getQuantity()),
                lot.getUnit(),
                lot.getLocationDescription(),
                lot.getProducerName(),
                lot.getProductionDate(),
                lot.getHarvestDate(),
                lot.getCreatedAt(),
                lot.getParentLotId(),
                lot.getTraceabilityStatus(),
                Quantities.normalize(lot.getAvailableQuantity()),
                lot.getRootLotId(),
                Quantities.normalize(lot.getCommittedQuantity()));
    }
}
