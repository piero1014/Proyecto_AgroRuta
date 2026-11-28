package site.clikplus.App_AgroRuta.transport.web;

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
import site.clikplus.App_AgroRuta.realtime.RealtimePublisher;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.ParticipantActionRequest;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperationStatus;
import site.clikplus.App_AgroRuta.transport.service.TransportOperationService;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.AssignVehicleRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.CreateTransportOperationRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.DeliveryRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.DeliveryResponse;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.MilestoneRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.PrepareRequest;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.TransportOperationResponse;

/** Ejecucion del transporte: ciclo de vida de la operacion y confirmacion de entrega. */
@RestController
@RequestMapping("/api/v1")
public class TransportOperationController {

    private final TransportOperationService service;
    private final RealtimePublisher realtime;
    private final CurrentActor currentActor;

    public TransportOperationController(TransportOperationService service, RealtimePublisher realtime,
            CurrentActor currentActor) {
        this.service = service;
        this.realtime = realtime;
        this.currentActor = currentActor;
    }

    /** Notifica el cambio de estado a las partes (ADR-046) despues de persistir. */
    private TransportOperationResponse notify(TransportOperationResponse op) {
        realtime.transportOperation(op, currentActor.operatorParticipant().orElse(null));
        return op;
    }

    @PostMapping("/logistics-agreements/{agreementId}/transport-operations")
    public ResponseEntity<TransportOperationResponse> create(@PathVariable UUID agreementId,
            @Valid @RequestBody CreateTransportOperationRequest request) {
        TransportOperationResponse body = notify(service.create(agreementId, request));
        return ResponseEntity.created(URI.create("/api/v1/transport-operations/" + body.id())).body(body);
    }

    @GetMapping("/transport-operations/{id}")
    public TransportOperationResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping("/transport-operations")
    public PageResponse<TransportOperationResponse> search(
            @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) TransportOperationStatus status,
            @RequestParam(required = false) UUID logisticsAgreementId,
            @RequestParam(required = false) UUID lotId,
            @RequestParam(required = false) UUID rootLotId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.search(participantId, status, logisticsAgreementId, lotId, rootLotId, page, size);
    }

    @PostMapping("/transport-operations/{id}/assign")
    public TransportOperationResponse assign(@PathVariable UUID id, @Valid @RequestBody AssignVehicleRequest request) {
        return notify(service.assign(id, request));
    }

    @PostMapping("/transport-operations/{id}/prepare")
    public TransportOperationResponse prepare(@PathVariable UUID id, @Valid @RequestBody PrepareRequest request) {
        return notify(service.prepare(id, request.participantId(), request.lots()));
    }

    @PostMapping("/transport-operations/{id}/start")
    public TransportOperationResponse start(@PathVariable UUID id, @Valid @RequestBody MilestoneRequest request) {
        return notify(service.start(id, request.participantId(), request.occurredAt()));
    }

    @PostMapping("/transport-operations/{id}/arrive")
    public TransportOperationResponse arrive(@PathVariable UUID id, @Valid @RequestBody MilestoneRequest request) {
        return notify(service.arrive(id, request.participantId(), request.occurredAt()));
    }

    @PostMapping("/transport-operations/{id}/delivery")
    public ResponseEntity<DeliveryResponse> confirmDelivery(@PathVariable UUID id,
            @Valid @RequestBody DeliveryRequest request) {
        DeliveryResponse delivery = service.confirmDelivery(id, request);
        notify(service.get(id));
        return ResponseEntity.status(HttpStatus.CREATED).body(delivery);
    }

    @GetMapping("/transport-operations/{id}/delivery")
    public DeliveryResponse getDelivery(@PathVariable UUID id) {
        return service.getDelivery(id);
    }

    @PostMapping("/transport-operations/{id}/complete")
    public TransportOperationResponse complete(@PathVariable UUID id, @Valid @RequestBody MilestoneRequest request) {
        return notify(service.complete(id, request.participantId(), request.occurredAt()));
    }

    @PostMapping("/transport-operations/{id}/cancel")
    public TransportOperationResponse cancel(@PathVariable UUID id, @Valid @RequestBody ParticipantActionRequest request) {
        return notify(service.cancel(id, request.participantId(), request.reason()));
    }
}
