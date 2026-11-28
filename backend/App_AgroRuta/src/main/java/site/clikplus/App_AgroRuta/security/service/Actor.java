package site.clikplus.App_AgroRuta.security.service;

import java.util.UUID;

import site.clikplus.App_AgroRuta.security.domain.UserRole;

/** Identidad autenticada de la peticion. participantId solo existe para OPERATOR. */
public record Actor(UUID userId, String username, UserRole role, UUID participantId) {

    public boolean isOperator() {
        return role == UserRole.OPERATOR;
    }
}
