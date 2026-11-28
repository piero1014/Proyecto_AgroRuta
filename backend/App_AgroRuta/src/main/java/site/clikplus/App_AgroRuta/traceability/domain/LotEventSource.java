package site.clikplus.App_AgroRuta.traceability.domain;

/** Origen del registro del evento. */
public enum LotEventSource {
    /** Registrado por un usuario operativo mediante la API. */
    USER,
    /** Generado automaticamente por el backend (alta, division). */
    SYSTEM
}
