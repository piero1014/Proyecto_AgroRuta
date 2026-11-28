package site.clikplus.App_AgroRuta.environment.domain;

import java.math.BigDecimal;

/** Variable observada, con su unidad obligatoria y rango fisico admitido. */
public enum EnvironmentalVariable {
    AIR_TEMPERATURE(MeasurementUnit.CELSIUS, new BigDecimal("-50"), new BigDecimal("70")),
    RELATIVE_HUMIDITY(MeasurementUnit.PERCENT, BigDecimal.ZERO, new BigDecimal("100"));

    private final MeasurementUnit unit;
    private final BigDecimal min;
    private final BigDecimal max;

    EnvironmentalVariable(MeasurementUnit unit, BigDecimal min, BigDecimal max) {
        this.unit = unit;
        this.min = min;
        this.max = max;
    }

    public MeasurementUnit unit() {
        return unit;
    }

    public BigDecimal min() {
        return min;
    }

    public BigDecimal max() {
        return max;
    }
}
