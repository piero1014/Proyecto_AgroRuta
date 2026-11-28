package site.clikplus.App_AgroRuta.tracking.domain;

/** Fuente de la posicion reportada. */
public enum TrackingSource {
    /** GPS del dispositivo movil (gpsAccuracyMeters obligatorio). */
    DEVICE_GPS,
    /** Posicion por red (wifi/antenas) del dispositivo (gpsAccuracyMeters obligatorio). */
    DEVICE_NETWORK,
    /** Ingresada manualmente (p. ej. punto de control); precision opcional. */
    MANUAL_ENTRY
}
