package site.clikplus.App_AgroRuta.common.commerce;

/** Modalidad de precio de una publicacion (contracts/domain-contracts.md, ProductOffer.priceMode). */
public enum PriceMode {
    /** Precio fijo: las propuestas deben usar exactamente el precio publicado; solo se negocia la cantidad. */
    FIXED,
    /** Precio de referencia negociable. */
    NEGOTIABLE,
    /** Sin precio publicado: se solicita cotizacion. */
    QUOTE_REQUESTED
}
