package site.clikplus.App_AgroRuta.transport.domain;

/** Resultado de la recepcion en destino. */
public enum ReceptionStatus {
    /** Se recibio todo lo transportado sin observaciones. */
    ACCEPTED,
    /** Se recibio todo lo transportado, con observaciones (obligatorias). */
    ACCEPTED_WITH_OBSERVATIONS,
    /** Se recibio una parte (0 < entregado < transportado); observaciones obligatorias. */
    PARTIAL,
    /** No se recibio nada (entregado = 0); observaciones obligatorias. */
    REJECTED
}
