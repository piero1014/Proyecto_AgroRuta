package site.clikplus.App_AgroRuta.publicaccess.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse.ConditionEstimate;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse.Days;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse.EnvironmentSummary;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse.MarketAge;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse.Route;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse.RouteLeg;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse.RoutePoint;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse.Status;

/**
 * Datos publicos derivados del QR (ADR-050): etapa logistica, tiempo en mercado, recorrido reducido, resumen
 * ambiental e indicador de condicion. Usa un numero fijo de consultas (4) sin importar cuantos eventos, puntos GPS
 * u observaciones existan. Nunca devuelve transportista, placa, conductor, receptor, precios ni coordenadas de
 * origen.
 * <p>
 * Alcance: el propio lote y sus ancestros hasta su separacion (lo que el consumidor tiene en la mano).
 */
@Component
public class PublicTraceabilityInsights {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    /** Maximo de puntos por tramo despues de simplificar. */
    static final int MAX_POINTS_PER_LEG = 40;
    /** Decimales de las coordenadas publicas (2 = ~1,1 km). */
    static final int PUBLIC_DECIMALS = 2;
    /** Tope de filas GPS leidas por consulta publica (protege la respuesta ante recorridos enormes). */
    static final int MAX_POINTS_READ = 20_000;

    public static final String DISCLAIMER = "Indicador orientativo calculado solo con el tiempo transcurrido y los datos "
            + "registrados. No certifica inocuidad, calidad ni aptitud para consumo.";
    public static final String METHOD = "Días desde la cosecha (o, si no se registró, desde la producción): "
            + "0–3 Reciente, 4–7 Normal, 8–15 Prolongado, más de 15 Muy prolongado. Confianza MEDIA con fecha de cosecha, "
            + "BAJA con fecha de producción. El transporte y el ambiente se informan como factores; no cambian el nivel "
            + "porque no hay un modelo de vida útil validado por producto.";

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public PublicTraceabilityInsights(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Resultado agregado para la ficha publica. */
    public record Insights(Status status, Days timeSinceRegistration, MarketAge marketAge,
            ConditionEstimate conditionEstimate, Route route, List<EnvironmentSummary> environment) {
    }

    private record Op(UUID id, String status, String origin, String destination, Instant started, Instant arrived,
            Instant delivered) {
    }

    public Insights compute(ProductLot lot, List<ProductLot> ancestors) {
        Instant now = Instant.now(clock);
        List<Op> ops = operations(lot, ancestors);
        Route route = route(ops);
        List<EnvironmentSummary> environment = environment(ops);
        MarketAge market = marketAge(lot, ancestors, now);
        Status status = status(ops);
        long sinceRegistration = Math.max(0, ChronoUnit.DAYS.between(lot.getCreatedAt().atZone(LIMA).toLocalDate(),
                LocalDate.now(clock.withZone(LIMA))));
        ConditionEstimate condition = condition(lot, market, route, environment);
        return new Insights(status, new Days(sinceRegistration), market, condition, route, environment);
    }

    // ------------------------------------------------------------------ consultas (4 en total)

    private static String in(int n) {
        return String.join(", ", Collections.nCopies(n, "?"));
    }

    /** Consulta 1: operaciones no canceladas del lote y de sus ancestros anteriores a la separacion. */
    private List<Op> operations(ProductLot lot, List<ProductLot> ancestors) {
        List<Object> args = new ArrayList<>();
        args.add(lot.getId());
        String cond = "tol.lot_id = ?";
        if (!ancestors.isEmpty()) {
            cond = "(" + cond + " OR (tol.lot_id IN (" + in(ancestors.size()) + ") AND o.created_at < ?))";
            ancestors.forEach(a -> args.add(a.getId()));
            args.add(Timestamp.from(lot.getCreatedAt()));
        }
        return jdbc.query("SELECT DISTINCT o.id, o.status, o.origin_description, o.destination_description, o.started_at,"
                + " o.arrived_at, o.delivered_at, o.created_at FROM transport_operations o JOIN transport_operation_lots tol"
                + " ON tol.transport_operation_id = o.id WHERE o.status <> 'CANCELLED' AND " + cond + " ORDER BY o.created_at",
                (rs, i) -> new Op((UUID) rs.getObject("id"), rs.getString("status"), rs.getString("origin_description"),
                        rs.getString("destination_description"), instant(rs.getTimestamp("started_at")),
                        instant(rs.getTimestamp("arrived_at")), instant(rs.getTimestamp("delivered_at"))),
                args.toArray());
    }

    /** Consulta 2: puntos GPS de todas las operaciones en una sola lectura; se simplifican en memoria. */
    private Route route(List<Op> ops) {
        String note = "Coordenadas aproximadas (≈1 km) de los puntos GPS registrados durante el transporte; "
                + "no se muestran posiciones que no se registraron.";
        if (ops.isEmpty()) {
            return new Route(List.of(), note);
        }
        Map<UUID, List<double[]>> raw = new LinkedHashMap<>();
        Map<UUID, List<Instant>> times = new LinkedHashMap<>();
        jdbc.query("SELECT transport_operation_id, latitude, longitude, captured_at FROM tracking_points WHERE"
                + " transport_operation_id IN (" + in(ops.size()) + ") ORDER BY transport_operation_id, captured_at LIMIT "
                + MAX_POINTS_READ, rs -> {
                    UUID op = (UUID) rs.getObject("transport_operation_id");
                    raw.computeIfAbsent(op, k -> new ArrayList<>()).add(new double[] { rs.getDouble("latitude"),
                            rs.getDouble("longitude") });
                    times.computeIfAbsent(op, k -> new ArrayList<>()).add(instant(rs.getTimestamp("captured_at")));
                }, ops.stream().map(Op::id).toArray());
        List<RouteLeg> legs = new ArrayList<>();
        for (Op op : ops) {
            List<double[]> pts = raw.getOrDefault(op.id(), List.of());
            List<Instant> ts = times.getOrDefault(op.id(), List.of());
            Instant end = op.delivered() != null ? op.delivered() : op.arrived();
            Long minutes = op.started() != null && end != null ? Duration.between(op.started(), end).toMinutes() : null;
            legs.add(new RouteLeg(op.status(), STATUS_LABEL.getOrDefault(op.status(), op.status()), op.origin(),
                    op.destination(), op.started(), op.arrived(), op.delivered(), minutes, pts.size(),
                    simplify(pts, ts)));
        }
        return new Route(legs, note);
    }

    /**
     * Reduce el recorrido: redondea a {@link #PUBLIC_DECIMALS} decimales, elimina puntos consecutivos iguales y, si
     * quedan mas de {@link #MAX_POINTS_PER_LEG}, toma una muestra uniforme conservando el primero y el ultimo.
     */
    static List<RoutePoint> simplify(List<double[]> pts, List<Instant> ts) {
        List<RoutePoint> unique = new ArrayList<>();
        double[] last = null;
        for (int i = 0; i < pts.size(); i++) {
            double lat = round(pts.get(i)[0]);
            double lon = round(pts.get(i)[1]);
            if (last != null && last[0] == lat && last[1] == lon) {
                continue;
            }
            last = new double[] { lat, lon };
            unique.add(new RoutePoint(lat, lon, ts.get(i), null));
        }
        List<RoutePoint> sampled = unique;
        if (unique.size() > MAX_POINTS_PER_LEG) {
            sampled = new ArrayList<>();
            double step = (unique.size() - 1) / (double) (MAX_POINTS_PER_LEG - 1);
            for (int k = 0; k < MAX_POINTS_PER_LEG; k++) {
                sampled.add(unique.get((int) Math.round(k * step)));
            }
        }
        List<RoutePoint> out = new ArrayList<>();
        for (int i = 0; i < sampled.size(); i++) {
            RoutePoint p = sampled.get(i);
            String label = i == 0 ? "Primer punto registrado" : i == sampled.size() - 1 ? "Último punto registrado" : null;
            out.add(new RoutePoint(p.latitude(), p.longitude(), p.capturedAt(), label));
        }
        return out;
    }

    static double round(double v) {
        return BigDecimal.valueOf(v).setScale(PUBLIC_DECIMALS, RoundingMode.HALF_UP).doubleValue();
    }

    /** Consulta 3: resumen ambiental agrupado en la base (sin lecturas individuales). */
    private List<EnvironmentSummary> environment(List<Op> ops) {
        if (ops.isEmpty()) {
            return List.of();
        }
        return jdbc.query("SELECT variable, unit, scope, source_type, MIN(observed_value) AS mn, MAX(observed_value) AS mx,"
                + " AVG(observed_value) AS av, COUNT(*) AS c, MIN(captured_at) AS f, MAX(captured_at) AS l"
                + " FROM environmental_observations WHERE transport_operation_id IN (" + in(ops.size()) + ")"
                + " GROUP BY variable, unit, scope, source_type ORDER BY variable, scope, source_type", (rs, i) -> {
                    String source = rs.getString("source_type");
                    boolean measured = !"WEATHER_ESTIMATE".equals(source);
                    return new EnvironmentSummary(rs.getString("variable"), rs.getString("unit"), rs.getString("scope"),
                            source, measured, scale(rs.getBigDecimal("mn")), scale(rs.getBigDecimal("mx")),
                            scale(rs.getBigDecimal("av")), rs.getLong("c"), instant(rs.getTimestamp("f")),
                            instant(rs.getTimestamp("l")), interpretation(rs.getString("scope"), source));
                }, ops.stream().map(Op::id).toArray());
    }

    static String interpretation(String scope, String source) {
        String where = "CARGO_COMPARTMENT".equals(scope) ? "aire del compartimento de carga" : "ambiente exterior";
        String how = switch (source) {
            case "PHYSICAL_SENSOR" -> "medido con sensor";
            case "MANUAL_READING" -> "lectura manual con instrumento";
            default -> "estimación meteorológica, no es una medición";
        };
        return "Condición del " + where + " (" + how + "). No representa la temperatura interna del producto.";
    }

    /** Consulta 4: ofertas que incluyen el lote o sus ancestros. */
    private MarketAge marketAge(ProductLot lot, List<ProductLot> ancestors, Instant now) {
        List<Object> ids = new ArrayList<>();
        ids.add(lot.getId());
        ancestors.forEach(a -> ids.add(a.getId()));
        Object[] row = jdbc.query("SELECT MIN(pl.created_at) AS first_at,"
                + " SUM(CASE WHEN pl.status = 'ACTIVE' THEN 1 ELSE 0 END) AS active,"
                + " MAX(COALESCE(pl.closed_at, pl.updated_at)) AS last_end FROM product_listings pl"
                + " WHERE pl.listing_type = 'OFFER' AND EXISTS (SELECT 1 FROM product_listing_lots pll"
                + " WHERE pll.listing_id = pl.id AND pll.lot_id IN (" + in(ids.size()) + "))",
                rs -> rs.next() ? new Object[] { rs.getTimestamp("first_at"), rs.getLong("active"), rs.getTimestamp("last_end") }
                        : null, ids.toArray());
        if (row == null || row[0] == null) {
            return null;
        }
        Instant first = ((Timestamp) row[0]).toInstant();
        boolean onMarket = ((Long) row[1]) > 0;
        Instant until = onMarket || row[2] == null ? now : ((Timestamp) row[2]).toInstant();
        long days = Math.max(0, ChronoUnit.DAYS.between(first.atZone(LIMA).toLocalDate(), until.atZone(LIMA).toLocalDate()));
        return new MarketAge(first, onMarket ? null : until, days, onMarket);
    }

    // ------------------------------------------------------------------ derivados (sin consultas)

    static final Map<String, String> STATUS_LABEL = Map.of("PENDING", "Por despachar", "ASSIGNED", "Por despachar",
            "READY", "Listo para salir", "IN_TRANSIT", "En tránsito", "ARRIVED", "Llegó a destino", "DELIVERED",
            "Entregado", "COMPLETED", "Entregado");

    private static Status status(List<Op> ops) {
        if (ops.stream().anyMatch(o -> o.status().equals("IN_TRANSIT") || o.status().equals("ARRIVED"))) {
            return new Status("IN_TRANSPORT", "En transporte");
        }
        if (ops.stream().anyMatch(o -> List.of("PENDING", "ASSIGNED", "READY").contains(o.status()))) {
            return new Status("SCHEDULED", "Por despachar");
        }
        if (ops.stream().anyMatch(o -> o.status().equals("DELIVERED") || o.status().equals("COMPLETED"))) {
            return new Status("DELIVERED", "Entregado");
        }
        return new Status("REGISTERED", "Registrado");
    }

    private ConditionEstimate condition(ProductLot lot, MarketAge market, Route route, List<EnvironmentSummary> env) {
        LocalDate today = LocalDate.now(clock.withZone(LIMA));
        String referenceType = lot.getHarvestDate() != null ? "HARVEST" : lot.getProductionDate() != null ? "PRODUCTION" : null;
        LocalDate reference = lot.getHarvestDate() != null ? lot.getHarvestDate() : lot.getProductionDate();
        List<String> factors = new ArrayList<>();
        if (market != null) {
            factors.add("Tiempo en mercado: " + market.days() + (market.days() == 1 ? " día" : " días")
                    + (market.onMarket() ? " (sigue publicado)" : ""));
        }
        long transportMinutes = route.legs().stream().filter(l -> l.durationMinutes() != null)
                .mapToLong(RouteLeg::durationMinutes).sum();
        if (transportMinutes > 0) {
            factors.add("Tiempo de transporte registrado: " + (transportMinutes < 120 ? transportMinutes + " min"
                    : Math.round(transportMinutes / 6.0) / 10.0 + " h"));
        }
        for (EnvironmentSummary e : env) {
            if ("AIR_TEMPERATURE".equals(e.variable()) && "CARGO_COMPARTMENT".equals(e.scope()) && e.measured()) {
                String range = e.min().compareTo(e.max()) == 0 ? e.min().toPlainString()
                        : e.min().toPlainString() + "–" + e.max().toPlainString();
                factors.add("Temperatura del compartimento de carga registrada: " + range + " °C (" + e.count()
                        + (e.count() == 1 ? " lectura)" : " lecturas)"));
            }
        }
        if (reference == null || reference.isAfter(today)) {
            factors.add(0, "No se registró fecha de cosecha ni de producción.");
            return new ConditionEstimate("INSUFFICIENT_DATA", "Datos insuficientes", null, null, null, null, factors,
                    METHOD, DISCLAIMER);
        }
        long days = ChronoUnit.DAYS.between(reference, today);
        String[] level = days <= 3 ? new String[] { "RECENT", "Reciente" }
                : days <= 7 ? new String[] { "NORMAL", "Normal" }
                        : days <= 15 ? new String[] { "PROLONGED", "Prolongado" } : new String[] { "EXTENDED", "Muy prolongado" };
        factors.add(0, ("HARVEST".equals(referenceType) ? "Cosechado hace " : "Producido hace ") + days
                + (days == 1 ? " día" : " días"));
        return new ConditionEstimate(level[0], level[1], "HARVEST".equals(referenceType) ? "MEDIUM" : "LOW", referenceType,
                reference, days, factors, METHOD, DISCLAIMER);
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private static BigDecimal scale(BigDecimal v) {
        return v == null ? null : v.setScale(1, RoundingMode.HALF_UP);
    }
}
