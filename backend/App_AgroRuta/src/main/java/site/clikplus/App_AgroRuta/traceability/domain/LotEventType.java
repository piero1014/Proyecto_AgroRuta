package site.clikplus.App_AgroRuta.traceability.domain;

/**
 * Tipos de evento de trazabilidad (contracts/domain-contracts.md, LotEvent).
 * <p>
 * Extensible: en BD se guarda como texto sin restriccion CHECK, por lo que agregar un tipo solo requiere
 * anadirlo aqui (indicando como se registra) y documentarlo en el contrato.
 */
public enum LotEventType {

    /** Alta del lote en la plataforma (automatico). */
    LOT_REGISTERED(Registration.SYSTEM),
    PRODUCED(Registration.USER),
    HARVESTED(Registration.USER),
    RECEIVED(Registration.USER),
    DISPATCHED(Registration.USER),
    IN_TRANSIT(Registration.USER),
    DELIVERED(Registration.USER),
    /** Movimiento fisico entre ubicaciones (custodia/ubicacion, no propiedad). Endpoint /movements. */
    MOVED(Registration.MOVEMENT),
    /** El lote fue dividido en sublotes (automatico, en el lote padre). */
    SUBDIVIDED(Registration.SYSTEM),
    /** El sublote fue creado por division de su padre (automatico, en el sublote). */
    CREATED_FROM_SUBDIVISION(Registration.SYSTEM),
    /** Correccion auditable de un evento anterior; requiere correctsEventId. */
    CORRECTION_RECORDED(Registration.USER),
    /**
     * (Sprint 3) Cantidad del lote comprometida en un acuerdo comercial (automatico, privado, no publico).
     * Es una operacion comercial: no implica movimiento fisico ni transferencia de propiedad todavia.
     */
    SALE_AGREED(Registration.SYSTEM),
    /** (Sprint 3) Acuerdo comercial cancelado: la cantidad vuelve al disponible (automatico, privado). */
    SALE_AGREEMENT_CANCELLED(Registration.SYSTEM),
    /**
     * (Sprint 4) Parte de la carga no fue recibida en destino (automatico, privado). Los hitos publicos del
     * transporte usan DISPATCHED (inicio), MOVED (llegada origen->destino) y DELIVERED (entrega), generados por el
     * backend con relatedOperationId = id de la operacion de transporte.
     */
    DELIVERY_REJECTED(Registration.SYSTEM),
    /** Transferencia de propiedad: reservado para cuando se registre la entrega del acuerdo (sprint posterior). */
    TRANSFERRED(Registration.RESERVED),
    /** Consolidacion de lotes: reservado para un sprint posterior. */
    CONSOLIDATED(Registration.RESERVED);

    /** Como puede originarse un evento de este tipo. */
    public enum Registration {
        /** Registrable mediante POST /api/v1/lots/{id}/events. */
        USER,
        /** Registrable mediante POST /api/v1/lots/{id}/movements. */
        MOVEMENT,
        /** Solo lo genera el backend como efecto de otra operacion. */
        SYSTEM,
        /** Definido en el contrato pero aun no habilitado. */
        RESERVED
    }

    private final Registration registration;

    LotEventType(Registration registration) {
        this.registration = registration;
    }

    public Registration registration() {
        return registration;
    }
}
