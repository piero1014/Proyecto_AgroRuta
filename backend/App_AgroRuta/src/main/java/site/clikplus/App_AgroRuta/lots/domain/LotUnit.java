package site.clikplus.App_AgroRuta.lots.domain;

/**
 * Unidad explicita de la cantidad de un lote. No se asume que todo se mide en kg.
 * Valores documentados en contracts/domain-contracts.md.
 */
public enum LotUnit {
    /** Kilogramo. */
    KG,
    /** Tonelada metrica. */
    T,
    /** Caja. */
    BOX,
    /** Unidad (pieza, cabeza de ganado, etc.). */
    UNIT
}
