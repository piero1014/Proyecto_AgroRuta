package site.clikplus.App_AgroRuta.marketplace.web;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import site.clikplus.App_AgroRuta.common.commerce.AgreementStatus;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.marketplace.service.CommercialAgreementService;
import site.clikplus.App_AgroRuta.marketplace.web.dto.AgreementDtos.CommercialAgreementResponse;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.ParticipantActionRequest;

/** Acuerdos comerciales. Se crean solo al aceptar una negociacion (no hay POST directo). */
@RestController
@RequestMapping("/api/v1/commercial-agreements")
public class CommercialAgreementController {

    private final CommercialAgreementService service;

    public CommercialAgreementController(CommercialAgreementService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    public CommercialAgreementResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    /** Historial comercial por participante, lote o lote original (rootLotId: toda la genealogia). */
    @GetMapping
    public PageResponse<CommercialAgreementResponse> search(
            @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) UUID lotId,
            @RequestParam(required = false) UUID rootLotId,
            @RequestParam(required = false) AgreementStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.search(participantId, lotId, rootLotId, status, page, size);
    }

    @PostMapping("/{id}/cancel")
    public CommercialAgreementResponse cancel(@PathVariable UUID id, @Valid @RequestBody ParticipantActionRequest request) {
        return service.cancel(id, request.participantId(), request.reason());
    }
}
