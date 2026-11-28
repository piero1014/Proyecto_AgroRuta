package site.clikplus.App_AgroRuta.environment.domain;

/**
 * Fuente del dato. No existe una fuente "telefono": la temperatura del celular (bateria/procesador) no mide el
 * ambiente ni la mercancia y no se acepta.
 */
public enum MeasurementSource {
    /** Sensor fisico identificado (data logger, termohigrometro del furgon). Requiere sensorReference. */
    PHYSICAL_SENSOR,
    /** Lectura manual con un instrumento (p. ej. termometro), registrada por una persona. */
    MANUAL_READING,
    /** Estimacion meteorologica de un proveedor para la ubicacion: es contexto ambiental exterior estimado. */
    WEATHER_ESTIMATE
}
