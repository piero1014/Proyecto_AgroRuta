package site.clikplus.App_AgroRuta.common.commerce;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** Fecha de negocio: las fechas sin hora (disponibilidad, fecha requerida) se interpretan en hora de Peru. */
public final class BusinessCalendar {

    public static final ZoneId ZONE = ZoneId.of("America/Lima");

    private BusinessCalendar() {
    }

    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(ZONE));
    }
}
