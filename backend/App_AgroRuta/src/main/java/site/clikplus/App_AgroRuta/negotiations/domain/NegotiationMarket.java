package site.clikplus.App_AgroRuta.negotiations.domain;

/** Mercado al que pertenece la negociacion. Cada uno produce un tipo de acuerdo distinto. */
public enum NegotiationMarket {
    /** Sobre una publicacion de productos; produce un acuerdo comercial. */
    PRODUCT,
    /** Sobre una publicacion de transporte; produce un acuerdo logistico. */
    TRANSPORT
}
