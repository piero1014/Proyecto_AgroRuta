package site.clikplus.App_AgroRuta.oversight.service;

import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.LIMA;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.LOT_STAGE;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.LOT_STAGES;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.ROLE;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.present;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.ts;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.oversight.service.OversightSql.DateRange;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.Dashboard;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.LotKpis;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.MarketKpis;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.NegotiationKpis;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ParticipantKpis;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ProductRow;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.SeriesPoint;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.TransportKpis;

/**
 * Metricas del panel (ADR-048), calculadas en el servidor con COUNT/GROUP BY: el navegador nunca descarga
 * registros para contar. Los indicadores de estado son una instantanea actual; los "InPeriod" y la serie usan el
 * intervalo pedido (fechas de Lima). El filtro productType se aplica a publicaciones, lotes, acuerdos,
 * negociaciones del mercado de productos y transportes que llevan lotes de ese producto; no a participantes.
 */
@Service
public class DashboardService {

    /** Una publicacion activa con mas de estos dias se considera estancada (indicador offersStale). */
    public static final int STALE_DAYS = 30;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(LIMA);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM").withZone(LIMA);

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public DashboardService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard(LocalDate from, LocalDate to, String productType) {
        DateRange range = DateRange.of(from, to, 30, clock);
        String product = present(productType) ? productType.trim().toUpperCase(Locale.ROOT) : null;
        boolean monthly = range.days() > 92;
        Instant now = Instant.now(clock);
        return new Dashboard(now, range.from(), range.to(), product, monthly ? "MONTH" : "DAY",
                participants(range, now), market(range, product, now), transport(range, product),
                negotiations(product), lots(range, product), series(range, product, monthly), byProduct(range, product));
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private ParticipantKpis participants(DateRange r, Instant now) {
        Map<String, Long> byRole = new TreeMap<>();
        jdbc.query("SELECT " + ROLE + " AS role, COUNT(*) AS c FROM participants p LEFT JOIN participant_profiles pp"
                + " ON pp.participant_id = p.id GROUP BY " + ROLE, rs -> {
                    byRole.put(rs.getString("role"), rs.getLong("c"));
                });
        long total = byRole.values().stream().mapToLong(Long::longValue).sum();
        return new ParticipantKpis(byRole.getOrDefault("PRODUCER", 0L), byRole.getOrDefault("CARRIER", 0L),
                byRole.getOrDefault("COLLECTOR", 0L), total,
                count("SELECT COUNT(*) FROM participants WHERE status = 'ACTIVE'"),
                count("SELECT COUNT(*) FROM participants WHERE registered_at >= ? AND registered_at < ?",
                        ts(r.start()), ts(r.end())),
                count("SELECT COUNT(*) FROM participants WHERE registered_at >= ?", ts(now.minus(Duration.ofDays(30)))));
    }

    private MarketKpis market(DateRange r, String product, Instant now) {
        String pf = product == null ? "" : " AND product_type = ?";
        Map<String, Long> byKey = new TreeMap<>();
        jdbc.query("SELECT listing_type, status, COUNT(*) AS c FROM product_listings WHERE 1 = 1" + pf
                + " GROUP BY listing_type, status", rs -> {
                    byKey.put(rs.getString("listing_type") + ":" + rs.getString("status"), rs.getLong("c"));
                }, args(product));
        Object[] periodArgs = args(ts(r.start()), ts(r.end()), product);
        long offersInPeriod = count("SELECT COUNT(*) FROM product_listings WHERE listing_type = 'OFFER'"
                + " AND created_at >= ? AND created_at < ?" + pf, periodArgs);
        long needsInPeriod = count("SELECT COUNT(*) FROM product_listings WHERE listing_type = 'PURCHASE_REQUEST'"
                + " AND created_at >= ? AND created_at < ?" + pf, periodArgs);
        long stale = count("SELECT COUNT(*) FROM product_listings WHERE listing_type = 'OFFER' AND status = 'ACTIVE'"
                + " AND created_at < ?" + pf, args(ts(now.minus(Duration.ofDays(STALE_DAYS))), product));
        return new MarketKpis(byKey.getOrDefault("OFFER:ACTIVE", 0L), byKey.getOrDefault("OFFER:FULLY_COMMITTED", 0L),
                byKey.getOrDefault("OFFER:CLOSED", 0L), offersInPeriod, stale,
                byKey.getOrDefault("PURCHASE_REQUEST:ACTIVE", 0L),
                byKey.getOrDefault("PURCHASE_REQUEST:FULLY_COMMITTED", 0L),
                byKey.getOrDefault("PURCHASE_REQUEST:CLOSED", 0L), needsInPeriod);
    }

    /** Condicion "la operacion lleva un lote del producto" (alias o). */
    private static String opProduct(String product) {
        return product == null ? "" : " AND EXISTS (SELECT 1 FROM transport_operation_lots tol JOIN product_lots l"
                + " ON l.id = tol.lot_id WHERE tol.transport_operation_id = o.id AND l.product_type = ?)";
    }

    private TransportKpis transport(DateRange r, String product) {
        String tf = product == null ? "" : " AND product_type = ?";
        long requestsActive = count("SELECT COUNT(*) FROM transport_listings WHERE listing_type = 'TRANSPORT_REQUEST'"
                + " AND status = 'ACTIVE'" + tf, args(product));
        long requestsInPeriod = count("SELECT COUNT(*) FROM transport_listings WHERE listing_type = 'TRANSPORT_REQUEST'"
                + " AND created_at >= ? AND created_at < ?" + tf, args(ts(r.start()), ts(r.end()), product));
        Map<String, Long> byStatus = new TreeMap<>();
        jdbc.query("SELECT o.status, COUNT(*) AS c FROM transport_operations o WHERE 1 = 1" + opProduct(product)
                + " GROUP BY o.status", rs -> {
                    byStatus.put(rs.getString("status"), rs.getLong("c"));
                }, args(product));
        long active = byStatus.entrySet().stream()
                .filter(e -> !e.getKey().equals("COMPLETED") && !e.getKey().equals("CANCELLED"))
                .mapToLong(Map.Entry::getValue).sum();
        long completedInPeriod = count("SELECT COUNT(*) FROM transport_operations o WHERE o.completed_at >= ?"
                + " AND o.completed_at < ?" + opProduct(product), args(ts(r.start()), ts(r.end()), product));
        return new TransportKpis(requestsActive, requestsInPeriod, active,
                byStatus.getOrDefault("IN_TRANSIT", 0L) + byStatus.getOrDefault("ARRIVED", 0L),
                byStatus.getOrDefault("COMPLETED", 0L), byStatus.getOrDefault("CANCELLED", 0L), completedInPeriod);
    }

    private NegotiationKpis negotiations(String product) {
        String nf = product == null ? "" : " AND n.market = 'PRODUCT' AND EXISTS (SELECT 1 FROM product_listings pl"
                + " WHERE pl.id = n.product_listing_id AND pl.product_type = ?)";
        Map<String, Long> byStatus = new TreeMap<>();
        jdbc.query("SELECT n.status, COUNT(*) AS c FROM negotiations n WHERE 1 = 1" + nf + " GROUP BY n.status", rs -> {
            byStatus.put(rs.getString("status"), rs.getLong("c"));
        }, args(product));
        long[] sample = { 0 };
        double[] hours = { 0 };
        jdbc.query("SELECT n.created_at AS s, n.closed_at AS e FROM negotiations n WHERE n.status = 'ACCEPTED'"
                + " AND n.closed_at IS NOT NULL" + nf, rs -> {
                    Timestamp s = rs.getTimestamp("s");
                    Timestamp e = rs.getTimestamp("e");
                    if (s != null && e != null) {
                        hours[0] += Duration.between(s.toInstant(), e.toInstant()).toMinutes() / 60.0;
                        sample[0]++;
                    }
                }, args(product));
        Double avg = sample[0] == 0 ? null : Math.round(hours[0] / sample[0] * 10) / 10.0;
        return new NegotiationKpis(byStatus.getOrDefault("PENDING", 0L) + byStatus.getOrDefault("COUNTEROFFERED", 0L),
                byStatus.getOrDefault("ACCEPTED", 0L), byStatus.getOrDefault("REJECTED", 0L),
                byStatus.getOrDefault("CANCELLED", 0L), byStatus.getOrDefault("EXPIRED", 0L), avg, sample[0]);
    }

    private LotKpis lots(DateRange r, String product) {
        String pf = product == null ? "" : " AND l.product_type = ?";
        long originals = count("SELECT COUNT(*) FROM product_lots l WHERE l.parent_lot_id IS NULL" + pf, args(product));
        long subLots = count("SELECT COUNT(*) FROM product_lots l WHERE l.parent_lot_id IS NOT NULL" + pf, args(product));
        long inPeriod = count("SELECT COUNT(*) FROM product_lots l WHERE l.parent_lot_id IS NULL AND l.created_at >= ?"
                + " AND l.created_at < ?" + pf, args(ts(r.start()), ts(r.end()), product));
        Map<String, Long> byStage = new LinkedHashMap<>();
        LOT_STAGES.forEach(s -> byStage.put(s, 0L));
        jdbc.query("SELECT x.stage, COUNT(*) AS c FROM (SELECT " + LOT_STAGE + " AS stage FROM product_lots l"
                + " WHERE l.parent_lot_id IS NULL" + pf + ") x GROUP BY x.stage", rs -> {
                    byStage.put(rs.getString("stage"), rs.getLong("c"));
                }, args(product));
        return new LotKpis(originals, subLots, inPeriod, byStage);
    }

    private List<SeriesPoint> series(DateRange r, String product, boolean monthly) {
        Map<String, long[]> buckets = new TreeMap<>();
        for (LocalDate d = r.from(); !d.isAfter(r.to()); d = d.plusDays(1)) {
            buckets.putIfAbsent(monthly ? d.toString().substring(0, 7) : d.toString(), new long[6]);
        }
        String pf = product == null ? "" : " AND product_type = ?";
        Object[] a = args(ts(r.start()), ts(r.end()), product);
        bucket(buckets, monthly, 0, "SELECT created_at AS t FROM product_listings WHERE listing_type = 'OFFER'"
                + " AND created_at >= ? AND created_at < ?" + pf, a);
        bucket(buckets, monthly, 1, "SELECT created_at AS t FROM product_listings WHERE listing_type = 'PURCHASE_REQUEST'"
                + " AND created_at >= ? AND created_at < ?" + pf, a);
        bucket(buckets, monthly, 2, "SELECT created_at AS t FROM product_lots WHERE parent_lot_id IS NULL"
                + " AND created_at >= ? AND created_at < ?" + pf, a);
        bucket(buckets, monthly, 3, "SELECT e.occurred_at AS t FROM lot_events e JOIN product_lots l ON l.id = e.lot_id"
                + " WHERE e.occurred_at >= ? AND e.occurred_at < ?" + (product == null ? "" : " AND l.product_type = ?"), a);
        bucket(buckets, monthly, 4, "SELECT accepted_at AS t FROM commercial_agreements WHERE accepted_at >= ?"
                + " AND accepted_at < ?" + pf, a);
        bucket(buckets, monthly, 5, "SELECT o.completed_at AS t FROM transport_operations o WHERE o.completed_at >= ?"
                + " AND o.completed_at < ?" + opProduct(product), a);
        List<SeriesPoint> out = new ArrayList<>();
        buckets.forEach((k, c) -> out.add(new SeriesPoint(k, c[0], c[1], c[2], c[3], c[4], c[5])));
        return out;
    }

    private void bucket(Map<String, long[]> buckets, boolean monthly, int index, String sql, Object[] args) {
        jdbc.query(sql, rs -> {
            Timestamp t = rs.getTimestamp("t");
            if (t != null) {
                String key = (monthly ? MONTH : DAY).format(t.toInstant());
                long[] c = buckets.get(key);
                if (c != null) {
                    c[index]++;
                }
            }
        }, args);
    }

    private List<ProductRow> byProduct(DateRange r, String product) {
        Map<String, long[]> rows = new TreeMap<>();
        String pf = product == null ? "" : " AND product_type = ?";
        jdbc.query("SELECT product_type, listing_type, COUNT(*) AS c FROM product_listings WHERE status = 'ACTIVE'" + pf
                + " GROUP BY product_type, listing_type", rs -> {
                    long[] c = rows.computeIfAbsent(rs.getString("product_type"), k -> new long[4]);
                    c["OFFER".equals(rs.getString("listing_type")) ? 0 : 1] += rs.getLong("c");
                }, args(product));
        jdbc.query("SELECT product_type, COUNT(*) AS c FROM product_lots WHERE parent_lot_id IS NULL" + pf
                + " GROUP BY product_type", rs -> {
                    rows.computeIfAbsent(rs.getString("product_type"), k -> new long[4])[2] += rs.getLong("c");
                }, args(product));
        jdbc.query("SELECT product_type, COUNT(*) AS c FROM commercial_agreements WHERE accepted_at >= ? AND accepted_at < ?"
                + pf + " GROUP BY product_type", rs -> {
                    rows.computeIfAbsent(rs.getString("product_type"), k -> new long[4])[3] += rs.getLong("c");
                }, args(ts(r.start()), ts(r.end()), product));
        List<ProductRow> out = new ArrayList<>();
        rows.forEach((k, c) -> out.add(new ProductRow(k, c[0], c[1], c[2], c[3])));
        return out;
    }

    /** Argumentos posicionales omitiendo los nulos (filtros opcionales no aplicados). */
    static Object[] args(Object... values) {
        List<Object> out = new ArrayList<>();
        for (Object v : values) {
            if (v != null) {
                out.add(v);
            }
        }
        return out.toArray();
    }
}
