package site.clikplus.App_AgroRuta.oversight.service;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import site.clikplus.App_AgroRuta.common.error.ValidationErrors;

/**
 * Utilidades SQL de las consultas de supervision (ADR-048). Solo SQL portable entre PostgreSQL y H2 (pruebas):
 * los agrupamientos por dia se hacen en Java con la zona de Lima.
 */
public final class OversightSql {

    public static final ZoneId LIMA = ZoneId.of("America/Lima");

    /** Rol del participante: el del perfil de registro (ADR-044) o, si no tiene perfil, el derivado del tipo. */
    public static final String ROLE = "COALESCE(pp.registration_role, CASE p.participant_type WHEN 'PRODUCER' THEN 'PRODUCER'"
            + " WHEN 'CARRIER' THEN 'CARRIER' ELSE 'COLLECTOR' END)";

    /** Operaciones de transporte que llevan el lote (o, si es original, cualquiera de sus fracciones). */
    private static final String LOT_OPS = "SELECT 1 FROM transport_operation_lots tol JOIN transport_operations o"
            + " ON o.id = tol.transport_operation_id WHERE (tol.lot_id = l.id OR (l.parent_lot_id IS NULL AND tol.root_lot_id = l.id))"
            + " AND o.status IN ";

    /**
     * Etapa logistica derivada de las operaciones de transporte registradas (no se guarda): IN_TRANSPORT si alguna
     * esta en transito o llego a destino; SCHEDULED si alguna esta por despachar; DELIVERED si alguna se entrego;
     * REGISTERED si no hay transporte. Requiere el alias {@code l} para product_lots.
     */
    public static final String LOT_STAGE = "CASE"
            + " WHEN EXISTS (" + LOT_OPS + "('IN_TRANSIT', 'ARRIVED')) THEN 'IN_TRANSPORT'"
            + " WHEN EXISTS (" + LOT_OPS + "('PENDING', 'ASSIGNED', 'READY')) THEN 'SCHEDULED'"
            + " WHEN EXISTS (" + LOT_OPS + "('DELIVERED', 'COMPLETED')) THEN 'DELIVERED'"
            + " ELSE 'REGISTERED' END";

    public static final List<String> LOT_STAGES = List.of("REGISTERED", "SCHEDULED", "IN_TRANSPORT", "DELIVERED");

    private OversightSql() {
    }

    /** Condiciones WHERE acumuladas con sus argumentos posicionales. */
    public static final class Where {
        private final List<String> parts = new ArrayList<>();
        private final List<Object> args = new ArrayList<>();

        public Where add(String condition, Object... values) {
            parts.add(condition);
            args.addAll(Arrays.asList(values));
            return this;
        }

        public String sql() {
            return parts.isEmpty() ? "" : " WHERE " + String.join(" AND ", parts);
        }

        public String and() {
            return parts.isEmpty() ? "" : " AND " + String.join(" AND ", parts);
        }

        public List<Object> args() {
            return args;
        }

        public Object[] argsWith(Object... extra) {
            List<Object> all = new ArrayList<>(args);
            all.addAll(Arrays.asList(extra));
            return all.toArray();
        }
    }

    /** Intervalo [start, end) en instantes a partir de fechas calendario de Lima (ambas inclusive). */
    public record DateRange(LocalDate from, LocalDate to, Instant start, Instant end) {

        public static DateRange of(LocalDate from, LocalDate to, int defaultDays, Clock clock) {
            LocalDate today = LocalDate.now(clock.withZone(LIMA));
            LocalDate t = to == null ? today : to;
            LocalDate f = from == null ? t.minusDays(defaultDays - 1L) : from;
            ValidationErrors errors = new ValidationErrors();
            if (f.isAfter(t)) {
                errors.add("from", "debe ser anterior o igual a to");
            } else if (ChronoUnit.DAYS.between(f, t) > 3660) {
                errors.add("from", "el intervalo no puede superar 10 anos");
            }
            errors.throwIfAny();
            return new DateRange(f, t, f.atStartOfDay(LIMA).toInstant(), t.plusDays(1).atStartOfDay(LIMA).toInstant());
        }

        /** Intervalo opcional: si no hay fechas, sin limite. */
        public static DateRange optional(LocalDate from, LocalDate to, Clock clock) {
            if (from == null && to == null) {
                return null;
            }
            LocalDate t = to == null ? LocalDate.now(clock.withZone(LIMA)) : to;
            LocalDate f = from == null ? LocalDate.of(2000, 1, 1) : from;
            return of(f, t, 1, clock);
        }

        public long days() {
            return ChronoUnit.DAYS.between(from, to) + 1;
        }
    }

    public static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    public static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }

    public static UUID uuid(ResultSet rs, String column) throws SQLException {
        Object o = rs.getObject(column);
        if (o == null) {
            return null;
        }
        return o instanceof UUID u ? u : UUID.fromString(o.toString());
    }

    public static BigDecimal decimal(ResultSet rs, String column) throws SQLException {
        return plain(rs.getBigDecimal(column));
    }

    /** Sin ceros a la derecha y sin notacion cientifica (1000.000 -> 1000, no 1E+3). */
    public static BigDecimal plain(BigDecimal d) {
        if (d == null) {
            return null;
        }
        BigDecimal s = d.stripTrailingZeros();
        return s.scale() < 0 ? s.setScale(0) : s;
    }

    public static Double nullableDouble(ResultSet rs, String column) throws SQLException {
        double d = rs.getDouble(column);
        return rs.wasNull() ? null : d;
    }

    /** Patron LIKE en minusculas con los comodines del usuario escapados. */
    public static String like(String q) {
        String s = q.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + s + "%";
    }

    public static boolean present(String s) {
        return s != null && !s.isBlank();
    }

    /** Lista separada por comas (p. ej. {@code productType=BANANA,AVOCADO}) en mayusculas, sin vacios. */
    public static List<String> csv(String value) {
        if (!present(value)) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .map(s -> s.toUpperCase(Locale.ROOT)).distinct().toList();
    }

    /** {@code col IN (?, ?, ...)} para una lista no vacia. */
    public static String in(String column, int n) {
        return column + " IN (" + String.join(", ", java.util.Collections.nCopies(n, "?")) + ")";
    }
}
