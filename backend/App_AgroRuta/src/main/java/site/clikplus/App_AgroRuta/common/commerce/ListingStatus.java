package site.clikplus.App_AgroRuta.common.commerce;

/**
 * Estado de una publicacion (productos o transporte).
 * ACTIVE -> FULLY_COMMITTED (toda la cantidad comprometida en acuerdos; vuelve a ACTIVE si se cancela un
 * acuerdo) ; ACTIVE/FULLY_COMMITTED -> CLOSED (cierre por quien publica; terminal).
 */
public enum ListingStatus {
    ACTIVE,
    FULLY_COMMITTED,
    CLOSED
}
