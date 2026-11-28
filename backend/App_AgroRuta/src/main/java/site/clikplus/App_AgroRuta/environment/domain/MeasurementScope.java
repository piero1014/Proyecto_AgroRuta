package site.clikplus.App_AgroRuta.environment.domain;

/**
 * Que se esta midiendo. No hay ambito "interior del producto": ninguna observacion se presenta como temperatura
 * interna de la mercancia ni permite afirmar inocuidad o aptitud para consumo.
 */
public enum MeasurementScope {
    /** Ambiente exterior en la ubicacion del vehiculo. */
    OUTDOOR_AMBIENT,
    /** Aire del compartimento de carga (solo con sensor fisico o lectura manual). */
    CARGO_COMPARTMENT
}
