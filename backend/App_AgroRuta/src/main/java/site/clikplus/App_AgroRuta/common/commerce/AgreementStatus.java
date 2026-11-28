package site.clikplus.App_AgroRuta.common.commerce;

/**
 * Estado de un acuerdo (comercial o logistico). ACTIVE -> CANCELLED (libera la reserva).
 * La ejecucion/entrega (COMPLETED) se incorporara con la logistica (Sprint 4).
 */
public enum AgreementStatus {
    ACTIVE,
    CANCELLED
}
