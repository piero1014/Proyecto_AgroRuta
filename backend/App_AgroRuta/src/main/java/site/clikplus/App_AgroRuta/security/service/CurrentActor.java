package site.clikplus.App_AgroRuta.security.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.security.domain.UserRole;

/**
 * Acceso a la identidad autenticada. Vacio si la seguridad esta desactivada (pruebas de Sprints 1-4) o si la
 * peticion es publica: en ese caso las reglas que dependen de la identidad no se aplican.
 */
@Component
public class CurrentActor {

    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_PARTICIPANT = "pid";
    public static final String CLAIM_USERNAME = "username";

    public Optional<Actor> get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            return Optional.empty();
        }
        String pid = jwt.getClaimAsString(CLAIM_PARTICIPANT);
        return Optional.of(new Actor(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString(CLAIM_USERNAME),
                UserRole.valueOf(jwt.getClaimAsString(CLAIM_ROLE)), pid == null ? null : UUID.fromString(pid)));
    }

    /** Participante del operador autenticado, si lo hay. */
    public Optional<UUID> operatorParticipant() {
        return get().filter(Actor::isOperator).map(Actor::participantId);
    }

    /**
     * Si la peticion la hace un operador, exige que sea el participante esperado (p. ej. el transportista de la
     * operacion). Sin autenticacion no hace nada.
     */
    public void requireParticipantIfOperator(UUID expected, String code, String message) {
        operatorParticipant().ifPresent(pid -> {
            if (!pid.equals(expected)) {
                throw new ForbiddenOperationException(code, message);
            }
        });
    }
}
