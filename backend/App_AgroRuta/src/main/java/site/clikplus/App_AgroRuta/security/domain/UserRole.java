package site.clikplus.App_AgroRuta.security.domain;

/** Roles de acceso (ADR-042). */
public enum UserRole {
    /** Administra la plataforma: lectura global, participantes, usuarios y reportes. No opera en el marketplace. */
    ADMIN,
    /** Solo lectura de reportes agregados. No modifica, aprueba ni bloquea operaciones. */
    REGULATOR,
    /** Actua como un participante (productor, intermediario, transportista, comprador...). */
    OPERATOR
}
