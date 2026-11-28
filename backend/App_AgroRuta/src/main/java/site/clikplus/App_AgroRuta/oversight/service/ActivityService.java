package site.clikplus.App_AgroRuta.oversight.service;

import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.LIMA;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.csv;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.decimal;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.in;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.instant;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.like;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.present;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.ts;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.uuid;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql.DateRange;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql.Where;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ActivityBucket;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ActivityRow;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ActivitySummary;

/**
 * Historial general (ADR-048): una vista de solo lectura compuesta con UNION ALL de los registros que ya existen.
 * No se crea una tabla de actividad ni se duplican datos: cada fila apunta a su registro de origen
 * (entityType + entityId). Los eventos de lote conservan el actor textual registrado en el evento.
 */
@Service
public class ActivityService {

    public static final Set<String> CATEGORIES = Set.of("LOT", "MARKET", "NEGOTIATION", "COMMERCE", "TRANSPORT", "USERS");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(LIMA);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM").withZone(LIMA);

    private static final String NU = "CAST(NULL AS UUID)";
    private static final String NS = "CAST(NULL AS VARCHAR(255))";
    private static final String NN = "CAST(NULL AS NUMERIC(14, 3))";
    private static final String OP_PRODUCT = "(SELECT MIN(xl.product_type) FROM transport_operation_lots xt JOIN product_lots xl"
            + " ON xl.id = xt.lot_id WHERE xt.transport_operation_id = o.id)";
    private static final String OP_LOT = "(SELECT MIN(xt.root_lot_code) FROM transport_operation_lots xt"
            + " WHERE xt.transport_operation_id = o.id)";

    /** Columnas: a_at, a_cat, a_type, a_pid, a_cid, a_product, a_lot_id, a_lot_code, a_location, a_qty, a_unit, a_etype, a_eid, a_extra. */
    private static final String UNION = String.join(" UNION ALL ",
            "SELECT e.occurred_at AS a_at, 'LOT' AS a_cat, e.event_type AS a_type,"
                    + " CASE WHEN e.event_type = 'LOT_REGISTERED' THEN l.registered_by_participant_id ELSE " + NU + " END AS a_pid,"
                    + " " + NU + " AS a_cid, l.product_type AS a_product, l.id AS a_lot_id, l.code AS a_lot_code,"
                    + " COALESCE(e.location_description, e.to_location_description, e.from_location_description) AS a_location,"
                    + " e.quantity AS a_qty, e.unit AS a_unit, 'LOT_EVENT' AS a_etype, e.id AS a_eid, e.actor_name AS a_extra"
                    + " FROM lot_events e JOIN product_lots l ON l.id = e.lot_id",
            "SELECT pl.created_at, 'MARKET', CASE pl.listing_type WHEN 'OFFER' THEN 'OFFER_PUBLISHED' ELSE 'NEED_PUBLISHED' END,"
                    + " pl.participant_id, " + NU + ", pl.product_type, " + NU + ", " + NS + ", pl.location_description,"
                    + " pl.quantity, pl.unit, 'PRODUCT_LISTING', pl.id, pl.listing_type FROM product_listings pl",
            "SELECT pl.closed_at, 'MARKET', 'LISTING_CLOSED', pl.participant_id, " + NU + ", pl.product_type, " + NU + ", "
                    + NS + ", pl.location_description, pl.quantity, pl.unit, 'PRODUCT_LISTING', pl.id, pl.listing_type"
                    + " FROM product_listings pl WHERE pl.closed_at IS NOT NULL",
            "SELECT tl.created_at, 'TRANSPORT', CASE tl.listing_type WHEN 'TRANSPORT_REQUEST' THEN 'TRANSPORT_REQUESTED'"
                    + " ELSE 'TRANSPORT_OFFERED' END, tl.participant_id, " + NU + ", tl.product_type, " + NU + ", " + NS + ","
                    + " tl.origin_description, tl.quantity, tl.unit, 'TRANSPORT_LISTING', tl.id, tl.destination_description"
                    + " FROM transport_listings tl",
            "SELECT n.created_at, 'NEGOTIATION', 'NEGOTIATION_STARTED', n.requester_participant_id, n.recipient_participant_id,"
                    + " pl.product_type, " + NU + ", " + NS + ", COALESCE(pl.location_description, n.pickup_location_description),"
                    + " " + NN + ", " + NS + ", 'NEGOTIATION', n.id, n.market FROM negotiations n"
                    + " LEFT JOIN product_listings pl ON pl.id = n.product_listing_id",
            "SELECT n.closed_at, 'NEGOTIATION', 'NEGOTIATION_' || n.status, n.requester_participant_id, n.recipient_participant_id,"
                    + " pl.product_type, " + NU + ", " + NS + ", COALESCE(pl.location_description, n.pickup_location_description),"
                    + " " + NN + ", " + NS + ", 'NEGOTIATION', n.id, n.market FROM negotiations n"
                    + " LEFT JOIN product_listings pl ON pl.id = n.product_listing_id WHERE n.closed_at IS NOT NULL",
            "SELECT ca.accepted_at, 'COMMERCE', 'AGREEMENT_COMMERCIAL', ca.seller_participant_id, ca.buyer_participant_id,"
                    + " ca.product_type, " + NU + ", (SELECT MIN(cl.lot_code) FROM commercial_agreement_lots cl WHERE cl.agreement_id = ca.id),"
                    + " " + NS + ", ca.quantity, ca.unit, 'COMMERCIAL_AGREEMENT', ca.id, ca.status FROM commercial_agreements ca",
            "SELECT la.accepted_at, 'TRANSPORT', 'AGREEMENT_LOGISTICS', la.carrier_participant_id, la.shipper_participant_id,"
                    + " " + NS + ", " + NU + ", " + NS + ", la.pickup_location_description, la.quantity, la.unit,"
                    + " 'LOGISTICS_AGREEMENT', la.id, la.delivery_location_description FROM logistics_agreements la",
            "SELECT o.started_at, 'TRANSPORT', 'TRANSPORT_STARTED', o.carrier_participant_id, o.shipper_participant_id,"
                    + " " + OP_PRODUCT + ", " + NU + ", " + OP_LOT + ", o.origin_description, o.quantity, o.unit,"
                    + " 'TRANSPORT_OPERATION', o.id, o.destination_description FROM transport_operations o WHERE o.started_at IS NOT NULL",
            "SELECT o.completed_at, 'TRANSPORT', 'TRANSPORT_COMPLETED', o.carrier_participant_id, o.shipper_participant_id,"
                    + " " + OP_PRODUCT + ", " + NU + ", " + OP_LOT + ", o.destination_description, o.quantity, o.unit,"
                    + " 'TRANSPORT_OPERATION', o.id, o.origin_description FROM transport_operations o WHERE o.completed_at IS NOT NULL",
            "SELECT o.cancelled_at, 'TRANSPORT', 'TRANSPORT_CANCELLED', o.carrier_participant_id, o.shipper_participant_id,"
                    + " " + OP_PRODUCT + ", " + NU + ", " + OP_LOT + ", o.origin_description, o.quantity, o.unit,"
                    + " 'TRANSPORT_OPERATION', o.id, o.cancel_reason FROM transport_operations o WHERE o.cancelled_at IS NOT NULL",
            "SELECT d.delivered_at, 'TRANSPORT', 'DELIVERY_RECORDED', d.receiver_participant_id, o.carrier_participant_id,"
                    + " " + OP_PRODUCT + ", " + NU + ", " + OP_LOT + ", o.destination_description, " + NN + ", " + NS + ","
                    + " 'TRANSPORT_OPERATION', o.id, d.reception_status FROM deliveries d"
                    + " JOIN transport_operations o ON o.id = d.transport_operation_id",
            "SELECT p.registered_at, 'USERS', 'PARTICIPANT_REGISTERED', p.id, " + NU + ", " + NS + ", " + NU + ", " + NS + ","
                    + " pp.location_description, " + NN + ", " + NS + ", 'PARTICIPANT', p.id, p.participant_type"
                    + " FROM participants p LEFT JOIN participant_profiles pp ON pp.participant_id = p.id");

    private static final String FROM = " FROM (" + UNION + ") a LEFT JOIN participants pa ON pa.id = a.a_pid"
            + " LEFT JOIN participants pc ON pc.id = a.a_cid";

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public ActivityService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record ActivityFilter(LocalDate from, LocalDate to, String category, String type, String productType,
            UUID participantId, String lotCode, String q) {
    }

    private Where where(ActivityFilter f, DateRange range) {
        List<String> categories = csv(f.category());
        if (!CATEGORIES.containsAll(categories)) {
            new ValidationErrors().add("category", "valores permitidos: " + new java.util.TreeSet<>(CATEGORIES)).throwIfAny();
        }
        Where w = new Where();
        if (range != null) {
            w.add("a.a_at >= ? AND a.a_at < ?", ts(range.start()), ts(range.end()));
        }
        if (!categories.isEmpty()) {
            w.add(in("a.a_cat", categories.size()), categories.toArray());
        }
        List<String> types = csv(f.type());
        if (!types.isEmpty()) {
            w.add(in("a.a_type", types.size()), types.toArray());
        }
        List<String> products = csv(f.productType());
        if (!products.isEmpty()) {
            w.add(in("a.a_product", products.size()), products.toArray());
        }
        if (f.participantId() != null) {
            w.add("(a.a_pid = ? OR a.a_cid = ?)", f.participantId(), f.participantId());
        }
        if (present(f.lotCode())) {
            w.add("LOWER(a.a_lot_code) LIKE ?", like(f.lotCode()));
        }
        if (present(f.q())) {
            String p = like(f.q());
            w.add("(LOWER(COALESCE(a.a_location, '')) LIKE ? OR LOWER(COALESCE(a.a_lot_code, '')) LIKE ?"
                    + " OR LOWER(COALESCE(pa.display_name, '')) LIKE ? OR LOWER(COALESCE(pc.display_name, '')) LIKE ?"
                    + " OR LOWER(COALESCE(a.a_product, '')) LIKE ? OR LOWER(COALESCE(a.a_extra, '')) LIKE ?)", p, p, p, p, p, p);
        }
        return w;
    }

    private static final String COLUMNS = "SELECT a.*, pa.display_name AS a_pname, pc.display_name AS a_cname";
    private static final String ORDER = " ORDER BY a.a_at DESC, a.a_eid";

    @Transactional(readOnly = true)
    public PageResponse<ActivityRow> search(ActivityFilter f, int page, int size) {
        Paging.of(page, size, org.springframework.data.domain.Sort.unsorted());
        Where w = where(f, DateRange.optional(f.from(), f.to(), clock));
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + FROM + w.sql(), Long.class, w.args().toArray());
        List<ActivityRow> rows = jdbc.query(COLUMNS + FROM + w.sql() + ORDER + " LIMIT ? OFFSET ?", (rs, i) -> map(rs),
                w.argsWith(size, (long) page * size));
        long t = total == null ? 0 : total;
        return new PageResponse<>(rows, page, size, t, (int) ((t + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public void forEach(ActivityFilter f, int max, Consumer<ActivityRow> consumer) {
        Where w = where(f, DateRange.optional(f.from(), f.to(), clock));
        jdbc.query(COLUMNS + FROM + w.sql() + ORDER + " LIMIT ?", (rs, i) -> map(rs), w.argsWith(max)).forEach(consumer);
    }

    /** Conteos por categoria y tipo, y serie temporal (dia o mes de Lima). Por defecto, ultimos 30 dias. */
    @Transactional(readOnly = true)
    public ActivitySummary summary(ActivityFilter f) {
        DateRange range = DateRange.of(f.from(), f.to(), 30, clock);
        boolean monthly = range.days() > 92;
        Where w = where(f, range);
        Map<String, Long> byCategory = new TreeMap<>();
        Map<String, Long> byType = new TreeMap<>();
        jdbc.query("SELECT a.a_cat, a.a_type, COUNT(*) AS c" + FROM + w.sql() + " GROUP BY a.a_cat, a.a_type", rs -> {
            byCategory.merge(rs.getString("a_cat"), rs.getLong("c"), Long::sum);
            byType.merge(rs.getString("a_type"), rs.getLong("c"), Long::sum);
        }, w.args().toArray());
        Map<String, Map<String, Long>> buckets = new TreeMap<>();
        for (LocalDate d = range.from(); !d.isAfter(range.to()); d = d.plusDays(1)) {
            buckets.putIfAbsent(monthly ? d.toString().substring(0, 7) : d.toString(), new TreeMap<>());
        }
        jdbc.query("SELECT a.a_at, a.a_cat" + FROM + w.sql(), rs -> {
            var at = instant(rs, "a_at");
            Map<String, Long> b = buckets.get((monthly ? MONTH : DAY).format(at));
            if (b != null) {
                b.merge(rs.getString("a_cat"), 1L, Long::sum);
            }
        }, w.args().toArray());
        List<ActivityBucket> series = new ArrayList<>();
        buckets.forEach((k, v) -> series.add(new ActivityBucket(k, v, v.values().stream().mapToLong(Long::longValue).sum())));
        return new ActivitySummary(range.from(), range.to(), monthly ? "MONTH" : "DAY", byCategory, byType, series);
    }

    private static ActivityRow map(ResultSet rs) throws SQLException {
        String type = rs.getString("a_type");
        BigDecimal qty = decimal(rs, "a_qty");
        String unit = rs.getString("a_unit");
        String product = rs.getString("a_product");
        String extra = rs.getString("a_extra");
        String lotCode = rs.getString("a_lot_code");
        return new ActivityRow(instant(rs, "a_at"), rs.getString("a_cat"), type,
                title(type, qty, unit, product, lotCode, extra, rs.getString("a_location")), uuid(rs, "a_pid"),
                rs.getString("a_pname"), uuid(rs, "a_cid"), rs.getString("a_cname"), product, uuid(rs, "a_lot_id"),
                lotCode, rs.getString("a_location"), qty, unit, rs.getString("a_etype"), uuid(rs, "a_eid"));
    }

    // ------------------------------------------------------------------ textos

    private static final Map<String, String> UNIT = Map.of("KG", "kg", "T", "t", "BOX", "cajas", "UNIT", "unidades");
    static final Map<String, String> LOT_EVENT = new LinkedHashMap<>();
    static {
        LOT_EVENT.put("LOT_REGISTERED", "Lote registrado");
        LOT_EVENT.put("PRODUCED", "Producción registrada");
        LOT_EVENT.put("HARVESTED", "Cosecha registrada");
        LOT_EVENT.put("RECEIVED", "Recepción del lote");
        LOT_EVENT.put("DISPATCHED", "Salida / despacho del lote");
        LOT_EVENT.put("IN_TRANSIT", "Lote en tránsito");
        LOT_EVENT.put("MOVED", "Traslado del lote");
        LOT_EVENT.put("DELIVERED", "Entrega del lote");
        LOT_EVENT.put("DELIVERY_REJECTED", "Cantidad no recibida en destino");
        LOT_EVENT.put("SUBDIVIDED", "División en sublotes");
        LOT_EVENT.put("CREATED_FROM_SUBDIVISION", "Sublote creado por división");
        LOT_EVENT.put("CORRECTION_RECORDED", "Corrección registrada");
        LOT_EVENT.put("SALE_AGREED", "Cantidad comprometida en venta");
        LOT_EVENT.put("SALE_AGREEMENT_CANCELLED", "Venta cancelada (cantidad liberada)");
        LOT_EVENT.put("TRANSFERRED", "Transferencia de propiedad");
        LOT_EVENT.put("CONSOLIDATED", "Consolidación");
    }

    private static final Map<String, String> RECEPTION = Map.of("ACCEPTED", "aceptada", "ACCEPTED_WITH_OBSERVATIONS",
            "aceptada con observaciones", "PARTIAL", "parcial", "REJECTED", "rechazada");

    /** Nombres de presentacion de los codigos del catalogo de las apps (lib/core/util/catalog.dart). */
    private static final Map<String, String> PRODUCT_NAMES = Map.ofEntries(Map.entry("BANANA", "Banano"),
            Map.entry("AVOCADO", "Palta"), Map.entry("POTATO", "Papa"), Map.entry("MANGO", "Mango"),
            Map.entry("TOMATO", "Tomate"), Map.entry("ONION", "Cebolla"), Map.entry("CORN", "Maíz"),
            Map.entry("LEMON", "Limón"), Map.entry("ORANGE", "Naranja"), Map.entry("GRAPE", "Uva"),
            Map.entry("APPLE", "Manzana"), Map.entry("CARROT", "Zanahoria"), Map.entry("RICE", "Arroz"),
            Map.entry("QUINOA", "Quinua"), Map.entry("COFFEE", "Café"), Map.entry("CACAO", "Cacao"),
            Map.entry("BLUEBERRY", "Arándano"), Map.entry("CATTLE", "Ganado vacuno"), Map.entry("MILK", "Leche"),
            Map.entry("CHICKEN", "Pollo"));

    static String product(String code) {
        if (code == null || code.isBlank()) {
            return "producto";
        }
        if (PRODUCT_NAMES.containsKey(code)) {
            return PRODUCT_NAMES.get(code);
        }
        String s = code.replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String amount(BigDecimal qty, String unit) {
        if (qty == null) {
            return "";
        }
        return qty.toPlainString() + " " + UNIT.getOrDefault(unit, unit == null ? "" : unit);
    }

    /** Texto legible del evento (es-PE), construido solo con datos registrados. */
    static String title(String type, BigDecimal qty, String unit, String productCode, String lotCode, String extra,
            String location) {
        String amount = amount(qty, unit);
        String product = product(productCode).toLowerCase(Locale.ROOT);
        String of = amount.isEmpty() ? product : amount + " de " + product;
        if (LOT_EVENT.containsKey(type)) {
            return LOT_EVENT.get(type) + (lotCode != null ? " " + lotCode : "");
        }
        return switch (type) {
            case "OFFER_PUBLISHED" -> "Publicó oferta de " + of;
            case "NEED_PUBLISHED" -> "Publicó necesidad de " + of;
            case "LISTING_CLOSED" -> "Cerró la publicación de " + product;
            case "TRANSPORT_REQUESTED" -> "Solicitó transporte" + (amount.isEmpty() ? "" : " para " + amount);
            case "TRANSPORT_OFFERED" -> "Ofreció transporte" + (amount.isEmpty() ? "" : " (capacidad " + amount + ")");
            case "NEGOTIATION_STARTED" -> "TRANSPORT".equals(extra) ? "Inició negociación de transporte"
                    : "Inició negociación de " + product;
            case "NEGOTIATION_ACCEPTED" -> "Negociación aceptada";
            case "NEGOTIATION_REJECTED" -> "Negociación rechazada";
            case "NEGOTIATION_CANCELLED" -> "Negociación cancelada";
            case "NEGOTIATION_EXPIRED" -> "Negociación vencida";
            case "AGREEMENT_COMMERCIAL" -> "Acuerdo comercial: " + of;
            case "AGREEMENT_LOGISTICS" -> "Acuerdo de transporte" + (amount.isEmpty() ? "" : " para " + amount);
            case "TRANSPORT_STARTED" -> "Inició transporte" + (location != null ? " desde " + location : "");
            case "TRANSPORT_COMPLETED" -> "Completó transporte" + (location != null ? " a " + location : "");
            case "TRANSPORT_CANCELLED" -> "Transporte cancelado";
            case "DELIVERY_RECORDED" -> "Entrega registrada" + (extra != null && RECEPTION.containsKey(extra)
                    ? " (" + RECEPTION.get(extra) + ")" : "");
            case "PARTICIPANT_REGISTERED" -> "Se registró en AgroRuta";
            default -> type;
        };
    }
}
