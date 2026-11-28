package site.clikplus.App_AgroRuta.participants.web;

import java.net.URI;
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
import site.clikplus.App_AgroRuta.administration.service.AuditService;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantType;
import site.clikplus.App_AgroRuta.participants.service.ParticipantService;
import site.clikplus.App_AgroRuta.participants.web.dto.ParticipantDtos.CreateParticipantRequest;
import site.clikplus.App_AgroRuta.participants.web.dto.ParticipantDtos.ParticipantResponse;

/** Registro basico de participantes. Sin autenticacion en Sprint 3. */
@RestController
@RequestMapping("/api/v1/participants")
public class ParticipantController {

    private final ParticipantService service;
    private final AuditService audit;

    public ParticipantController(ParticipantService service, AuditService audit) {
        this.service = service;
        this.audit = audit;
    }

    @PostMapping
    public ResponseEntity<ParticipantResponse> create(@Valid @RequestBody CreateParticipantRequest request) {
        ParticipantResponse body = ParticipantResponse.of(service.create(request));
        audit.record("PARTICIPANT_CREATED", "PARTICIPANT", body.id().toString(),
                "displayName=" + body.displayName() + "; type=" + body.participantType());
        return ResponseEntity.created(URI.create("/api/v1/participants/" + body.id())).body(body);
    }

    @GetMapping("/{id}")
    public ParticipantResponse get(@PathVariable UUID id) {
        return ParticipantResponse.of(service.get(id));
    }

    @GetMapping
    public PageResponse<ParticipantResponse> list(
            @RequestParam(required = false) ParticipantType participantType,
            @RequestParam(required = false) ParticipantCapability capability,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.list(participantType, capability, page, size), ParticipantResponse::of);
    }
}
