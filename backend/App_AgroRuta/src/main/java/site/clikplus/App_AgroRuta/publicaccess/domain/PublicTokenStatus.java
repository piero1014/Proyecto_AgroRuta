package site.clikplus.App_AgroRuta.publicaccess.domain;

/** Estado del token publico. Un token REVOKED ya no resuelve la consulta publica. */
public enum PublicTokenStatus {
    ACTIVE,
    REVOKED
}
