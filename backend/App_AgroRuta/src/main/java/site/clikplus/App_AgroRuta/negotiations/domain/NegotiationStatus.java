package site.clikplus.App_AgroRuta.negotiations.domain;

/**
 * Estados de una negociacion.
 *
 * <pre>
 * (cotizacion)  -> PENDING
 * PENDING        --contraoferta-->  COUNTEROFFERED
 * COUNTEROFFERED --contraoferta-->  COUNTEROFFERED
 * PENDING | COUNTEROFFERED --aceptar-->  ACCEPTED   (crea el acuerdo)
 * PENDING | COUNTEROFFERED --rechazar--> REJECTED
 * PENDING | COUNTEROFFERED --cancelar--> CANCELLED  (cualquiera de las partes, o cierre de la publicacion)
 * PENDING | COUNTEROFFERED --vencimiento de la ultima propuesta--> EXPIRED
 * </pre>
 *
 * ACCEPTED, REJECTED, CANCELLED y EXPIRED son terminales: no admiten mas cambios.
 */
public enum NegotiationStatus {
    PENDING,
    COUNTEROFFERED,
    ACCEPTED,
    REJECTED,
    CANCELLED,
    EXPIRED;

    public boolean isOpen() {
        return this == PENDING || this == COUNTEROFFERED;
    }
}
