package site.clikplus.App_AgroRuta.common.commerce;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Base de calculo del importe de una propuesta. */
public enum PricingBasis {
    /** unitPrice es por unidad de cantidad (p. ej. PEN por KG). Importe = quantity x unitPrice. */
    PER_UNIT,
    /** unitPrice es el importe total del servicio (p. ej. tarifa por viaje). Importe = unitPrice. */
    FLAT;

    public BigDecimal total(BigDecimal quantity, BigDecimal unitPrice) {
        BigDecimal raw = this == PER_UNIT ? quantity.multiply(unitPrice) : unitPrice;
        return raw.setScale(2, RoundingMode.HALF_UP);
    }
}
