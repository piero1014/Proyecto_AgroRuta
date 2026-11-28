package site.clikplus.App_AgroRuta.negotiations.service;

import java.util.List;

import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;

/**
 * La ultima propuesta vencio. La transaccion NO se revierte con esta excepcion: el cambio de estado a
 * EXPIRED se persiste y luego se informa 409 NEGOTIATION_EXPIRED.
 */
public class NegotiationExpiredException extends BusinessConflictException {

    public NegotiationExpiredException() {
        super("NEGOTIATION_EXPIRED", "La ultima propuesta vencio; la negociacion paso a EXPIRED", List.of());
    }
}
