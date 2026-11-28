package site.clikplus.App_AgroRuta.common.util;

import java.math.BigDecimal;

/** Utilidades para cantidades decimales. */
public final class Quantities {

    private Quantities() {
    }

    /** Quita ceros de relleno (1000.000 -> 1000, 12.500 -> 12.5) sin pasar a notacion cientifica. */
    public static BigDecimal normalize(BigDecimal value) {
        if (value == null) {
            return null;
        }
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
