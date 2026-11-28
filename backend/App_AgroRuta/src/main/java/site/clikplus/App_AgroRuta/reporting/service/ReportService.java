package site.clikplus.App_AgroRuta.reporting.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.reporting.web.dto.ReportSummary;
import site.clikplus.App_AgroRuta.reporting.web.dto.ReportSummary.DeliveredQuantity;
import site.clikplus.App_AgroRuta.reporting.web.dto.ReportSummary.MonthBucket;
import site.clikplus.App_AgroRuta.reporting.web.dto.ReportSummary.ProductAggregate;
import site.clikplus.App_AgroRuta.reporting.web.dto.ReportSummary.StatusCount;
import site.clikplus.App_AgroRuta.reporting.web.dto.ReportSummary.UnitQuantity;

/**
 * Agregados de solo lectura para regulador y administrador (ADR-043). Consultas GROUP BY portables
 * (PostgreSQL y H2). El intervalo [from, to) se aplica sobre la fecha de registro de cada entidad.
 */
@Service
public class ReportService {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM").withZone(LIMA);

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public ReportService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Filtro de intervalo sobre una columna de instante. */
    private record Range(Instant from, Instant to) {

        String where(String column) {
            return " WHERE " + column + " >= ? AND " + column + " < ?";
        }

        Object[] args() {
            return new Object[] { Timestamp.from(from), Timestamp.from(to) };
        }
    }

    @Transactional(readOnly = true)
    public ReportSummary summary(Instant from, Instant to) {
        ValidationErrors errors = new ValidationErrors();
        if (from != null && to != null && !from.isBefore(to)) {
            errors.add("from", "debe ser anterior a to");
        }
        errors.throwIfAny();
        Range r = new Range(from == null ? Instant.parse("2000-01-01T00:00:00Z") : from,
                to == null ? Instant.parse("2100-01-01T00:00:00Z") : to);

        return new ReportSummary(Instant.now(clock), from, to, lots(r), marketplace(r), transport(r), monthly(r));
    }

    private ReportSummary.Lots lots(Range r) {
        List<ProductAggregate> byProduct = new ArrayList<>();
        Map<String, long[]> counts = new LinkedHashMap<>();
        Map<String, BigDecimal> quantities = new LinkedHashMap<>();
        jdbc.query("SELECT product_type, unit, CASE WHEN parent_lot_id IS NULL THEN 1 ELSE 0 END AS original, COUNT(*) AS c,"
                + " SUM(quantity) AS q FROM product_lots" + r.where("created_at")
                + " GROUP BY product_type, unit, CASE WHEN parent_lot_id IS NULL THEN 1 ELSE 0 END ORDER BY product_type, unit",
                rs -> {
                    String key = rs.getString("product_type") + "|" + rs.getString("unit");
                    long[] c = counts.computeIfAbsent(key, k -> new long[2]);
                    if (rs.getInt("original") == 1) {
                        c[0] += rs.getLong("c");
                        quantities.merge(key, rs.getBigDecimal("q"), BigDecimal::add);
                    } else {
                        c[1] += rs.getLong("c");
                    }
                }, r.args());
        long originals = 0, subs = 0;
        for (var e : counts.entrySet()) {
            String[] k = e.getKey().split("\\|");
            byProduct.add(new ProductAggregate(k[0], k[1], e.getValue()[0], e.getValue()[1],
                    Quantities.normalize(quantities.getOrDefault(e.getKey(), BigDecimal.ZERO))));
            originals += e.getValue()[0];
            subs += e.getValue()[1];
        }
        byProduct.sort((a, b) -> Long.compare(b.originalLots(), a.originalLots()));
        return new ReportSummary.Lots(originals, subs, byProduct);
    }

    private ReportSummary.Marketplace marketplace(Range r) {
        return new ReportSummary.Marketplace(
                statusCounts("SELECT listing_type AS g, status, COUNT(*) AS c FROM product_listings" + r.where("created_at")
                        + " GROUP BY listing_type, status", r),
                statusCounts("SELECT listing_type AS g, status, COUNT(*) AS c FROM transport_listings" + r.where("created_at")
                        + " GROUP BY listing_type, status", r),
                statusCounts("SELECT market AS g, status, COUNT(*) AS c FROM negotiations" + r.where("created_at")
                        + " GROUP BY market, status", r),
                countBy("SELECT status AS k, COUNT(*) AS c FROM commercial_agreements" + r.where("accepted_at")
                        + " GROUP BY status", r),
                jdbc.query("SELECT unit, SUM(quantity) AS q FROM commercial_agreements" + r.where("accepted_at")
                        + " AND status <> 'CANCELLED' GROUP BY unit ORDER BY unit",
                        (rs, i) -> new UnitQuantity(rs.getString("unit"), Quantities.normalize(rs.getBigDecimal("q"))),
                        r.args()),
                countBy("SELECT status AS k, COUNT(*) AS c FROM logistics_agreements" + r.where("accepted_at")
                        + " GROUP BY status", r));
    }

    private ReportSummary.Transport transport(Range r) {
        List<DeliveredQuantity> delivered = jdbc.query(
                "SELECT dl.unit, SUM(dl.transported_quantity) AS t, SUM(dl.delivered_quantity) AS d FROM delivery_lots dl"
                        + " JOIN deliveries d ON d.id = dl.delivery_id" + r.where("d.recorded_at")
                        + " GROUP BY dl.unit ORDER BY dl.unit",
                (rs, i) -> {
                    BigDecimal t = rs.getBigDecimal("t"), d = rs.getBigDecimal("d");
                    return new DeliveredQuantity(rs.getString("unit"), Quantities.normalize(t), Quantities.normalize(d),
                            Quantities.normalize(t.subtract(d)));
                }, r.args());
        ReportSummary.Tracking tracking = jdbc.queryForObject(
                "SELECT COUNT(*) AS c, AVG(gps_accuracy_meters) AS a, COUNT(DISTINCT transport_operation_id) AS o"
                        + " FROM tracking_points" + r.where("captured_at"),
                (rs, i) -> {
                    double avg = rs.getDouble("a");
                    return new ReportSummary.Tracking(rs.getLong("c"),
                            rs.wasNull() ? null : Math.round(avg * 10) / 10.0, rs.getLong("o"));
                }, r.args());
        return new ReportSummary.Transport(
                countBy("SELECT status AS k, COUNT(*) AS c FROM transport_operations" + r.where("created_at")
                        + " GROUP BY status", r),
                countBy("SELECT reception_status AS k, COUNT(*) AS c FROM deliveries" + r.where("recorded_at")
                        + " GROUP BY reception_status", r),
                delivered, tracking,
                countBy("SELECT source_type AS k, COUNT(*) AS c FROM environmental_observations" + r.where("captured_at")
                        + " GROUP BY source_type", r));
    }

    /** Series mensuales (hora de Lima). Se agrupa en Java para no depender de funciones de fecha del motor. */
    private List<MonthBucket> monthly(Range r) {
        Map<String, long[]> months = new TreeMap<>();
        bucket(months, 0, "SELECT created_at AS t FROM product_lots" + r.where("created_at") + " AND parent_lot_id IS NULL", r);
        bucket(months, 1, "SELECT started_at AS t FROM transport_operations" + r.where("started_at"), r);
        bucket(months, 2, "SELECT completed_at AS t FROM transport_operations" + r.where("completed_at"), r);
        bucket(months, 3, "SELECT accepted_at AS t FROM commercial_agreements" + r.where("accepted_at"), r);
        List<MonthBucket> out = new ArrayList<>();
        months.forEach((m, c) -> out.add(new MonthBucket(m, c[0], c[1], c[2], c[3])));
        return out;
    }

    private void bucket(Map<String, long[]> months, int index, String sql, Range r) {
        jdbc.query(sql, rs -> {
            Timestamp t = rs.getTimestamp("t");
            if (t != null) {
                months.computeIfAbsent(MONTH.format(t.toInstant()), k -> new long[4])[index]++;
            }
        }, r.args());
    }

    private List<StatusCount> statusCounts(String sql, Range r) {
        return jdbc.query(sql + " ORDER BY 1, 2",
                (rs, i) -> new StatusCount(rs.getString("g"), rs.getString("status"), rs.getLong("c")), r.args());
    }

    private Map<String, Long> countBy(String sql, Range r) {
        Map<String, Long> out = new TreeMap<>();
        jdbc.query(sql, rs -> {
            out.put(rs.getString("k"), rs.getLong("c"));
        }, r.args());
        return out;
    }
}
