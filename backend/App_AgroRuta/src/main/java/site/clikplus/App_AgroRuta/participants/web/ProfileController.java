package site.clikplus.App_AgroRuta.participants.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.participants.service.ProfileService;
import site.clikplus.App_AgroRuta.participants.web.dto.ProfileDtos.ProfileResponse;
import site.clikplus.App_AgroRuta.participants.web.dto.ProfileDtos.UpdateProfileRequest;
import site.clikplus.App_AgroRuta.security.service.Actor;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;

/** Perfil propio del operador autenticado (ADR-044). No existe lectura del perfil de otro participante. */
@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {

    public static final String OPERATOR_REQUIRED_CODE = "PROFILE_REQUIRES_OPERATOR";

    private final ProfileService service;
    private final CurrentActor currentActor;

    public ProfileController(ProfileService service, CurrentActor currentActor) {
        this.service = service;
        this.currentActor = currentActor;
    }

    private Actor operator() {
        return currentActor.get().filter(Actor::isOperator).orElseThrow(() -> new ForbiddenOperationException(
                OPERATOR_REQUIRED_CODE, "Solo una cuenta de operador (participante) tiene perfil"));
    }

    @GetMapping
    public ProfileResponse get() {
        Actor a = operator();
        return service.get(a.participantId(), a.username());
    }

    @PutMapping
    public ProfileResponse update(@Valid @RequestBody UpdateProfileRequest request) {
        Actor a = operator();
        return service.update(a.participantId(), a.username(), request);
    }
}
