package site.clikplus.App_AgroRuta.participants.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Capacidad con la que un participante puede actuar en una operacion. Un participante puede tener varias;
 * cada publicacion/negociacion registra la capacidad concreta con la que actua.
 */
public enum ParticipantCapability {
    PRODUCER,
    INTERMEDIARY,
    /** Acopiador. */
    COLLECTOR,
    BUYER,
    SELLER,
    CARRIER;

    /** Capacidades que pueden publicar una oferta de producto (lado vendedor). */
    public static final Set<ParticipantCapability> PRODUCT_SELLER_SIDE = EnumSet.of(PRODUCER, INTERMEDIARY, COLLECTOR, SELLER);
    /** Capacidades del lado comprador. */
    public static final Set<ParticipantCapability> PRODUCT_BUYER_SIDE = EnumSet.of(INTERMEDIARY, COLLECTOR, BUYER);
    /** Capacidad requerida para prestar el servicio de transporte. */
    public static final Set<ParticipantCapability> CARRIER_SIDE = EnumSet.of(CARRIER);
    /** Cualquier capacidad puede solicitar transporte. */
    public static final Set<ParticipantCapability> ANY = EnumSet.allOf(ParticipantCapability.class);
}
