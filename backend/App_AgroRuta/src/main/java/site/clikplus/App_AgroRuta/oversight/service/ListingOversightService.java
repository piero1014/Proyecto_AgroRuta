package site.clikplus.App_AgroRuta.oversight.service;

import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.ROLE;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.csv;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.decimal;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.in;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.instant;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.like;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.nullableDouble;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.present;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.ts;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.uuid;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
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
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ListingRow;

/**
 * Publicaciones del mercado de productos (ofertas y necesidades) para supervision, con filtros y orden en el
 * servidor (ADR-048). Antiguedad: dias completos desde la publicacion; los rangos del filtro {@code age} son
 * LT_24H (0 dias), D1_3, D4_7, D8_30 y GT_30 (31 o mas), medidos respecto de ahora.
 */
@Service
public class ListingOversightService {

    public static final Set<String> AGE_BUCKETS = Set.of("LT_24H", "D1_3", "D4_7", "D8_30", "GT_30");
    private static final Set<String> LISTING_TYPES = Set.of("OFFER", "PURCHASE_REQUEST");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "FULLY_COMMITTED", "CLOSED");
    private static final Map<String, String> SORTS = Map.of("createdAt", "l.created_at", "productType", "l.product_type",
            "quantity", "l.quantity", "participantName", "p.display_name", "status", "l.status",
            "location", "l.location_description");

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final OversightAccess access;

    public ListingOversightService(JdbcTemplate jdbc, Clock clock, OversightAccess access) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.access = access;
    }

    /** Filtros de publicaciones (los mismos para la vista y la exportacion CSV). */
    public record ListingFilter(String listingType, String productType, String status, String age, LocalDate from,
            LocalDate to, String q, UUID participantId, String sort) {
    }

    /** Clasificacion visual de antiguedad (documentada en el contrato §15.2). */
    public static String ageCategory(long days) {
        if (days <= 3) {
            return "RECENT";
        }
        if (days <= 7) {
            return "NORMAL";
        }
        return days <= 30 ? "OLD" : "VERY_OLD";
    }

    private static final String FROM = " FROM product_listings l JOIN participants p ON p.id = l.participant_id"
            + " LEFT JOIN participant_profiles pp ON pp.participant_id = p.id";

    private Where where(ListingFilter f) {
        ValidationErrors errors = new ValidationErrors();
        Where w = new Where();
        List<String> types = csv(f.listingType());
        if (!LISTING_TYPES.containsAll(types)) {
            errors.add("listingType", "valores permitidos: OFFER, PURCHASE_REQUEST");
        }
        List<String> statuses = csv(f.status());
        if (!STATUSES.containsAll(statuses)) {
            errors.add("status", "valores permitidos: ACTIVE, FULLY_COMMITTED, CLOSED");
        }
        String age = present(f.age()) ? f.age().trim().toUpperCase(Locale.ROOT) : null;
        if (age != null && !AGE_BUCKETS.contains(age)) {
            errors.add("age", "valores permitidos: LT_24H, D1_3, D4_7, D8_30, GT_30");
        }
        if (present(f.sort()) && !SORTS.containsKey(f.sort().split(",")[0].trim())) {
            errors.add("sort", "campos permitidos: " + new TreeSet<>(SORTS.keySet()));
        }
        errors.throwIfAny();
        if (!types.isEmpty()) {
            w.add(in("l.listing_type", types.size()), types.toArray());
        }
        if (!statuses.isEmpty()) {
            w.add(in("l.status", statuses.size()), statuses.toArray());
        }
        List<String> products = csv(f.productType());
        if (!products.isEmpty()) {
            w.add(in("l.product_type", products.size()), products.toArray());
        }
        if (age != null) {
            Instant now = Instant.now(clock);
            int minDays = switch (age) {
                case "LT_24H" -> 0;
                case "D1_3" -> 1;
                case "D4_7" -> 4;
                case "D8_30" -> 8;
                default -> 31;
            };
            Integer maxDays = switch (age) {
                case "LT_24H" -> 0;
                case "D1_3" -> 3;
                case "D4_7" -> 7;
                case "D8_30" -> 30;
                default -> null;
            };
            // ageDays >= min  <=>  created_at <= now - min ; ageDays <= max  <=>  created_at > now - (max + 1)
            w.add("l.created_at <= ?", ts(now.minus(Duration.ofDays(minDays))));
            if (maxDays != null) {
                w.add("l.created_at > ?", ts(now.minus(Duration.ofDays(maxDays + 1L))));
            }
        }
        DateRange range = DateRange.optional(f.from(), f.to(), clock);
        if (range != null) {
            w.add("l.created_at >= ? AND l.created_at < ?", ts(range.start()), ts(range.end()));
        }
        if (f.participantId() != null) {
            w.add("l.participant_id = ?", f.participantId());
        }
        if (present(f.q())) {
            String p = like(f.q());
            w.add("(LOWER(l.location_description) LIKE ? OR LOWER(p.display_name) LIKE ? OR LOWER(l.product_type) LIKE ?"
                    + " OR LOWER(COALESCE(l.variety, '')) LIKE ?)", p, p, p, p);
        }
        return w;
    }

    private static String orderBy(String sort) {
        if (!present(sort)) {
            return " ORDER BY l.created_at DESC, l.id";
        }
        String[] parts = sort.split(",");
        String dir = parts.length > 1 && parts[1].trim().equalsIgnoreCase("asc") ? "ASC" : "DESC";
        return " ORDER BY " + SORTS.get(parts[0].trim()) + " " + dir + ", l.id";
    }

    private static final String COLUMNS = "SELECT l.id, l.listing_type, l.product_type, l.variety, l.quality, l.quantity,"
            + " l.committed_quantity, l.unit, l.price_mode, l.unit_price, l.currency, l.participant_id, p.display_name,"
            + " " + ROLE + " AS role, l.acting_capability, l.location_description, l.latitude, l.longitude, l.created_at,"
            + " l.closed_at, l.status";

    @Transactional(readOnly = true)
    public PageResponse<ListingRow> search(ListingFilter f, int page, int size) {
        Paging.of(page, size, org.springframework.data.domain.Sort.unsorted());
        Where w = where(f);
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + FROM + w.sql(), Long.class, w.args().toArray());
        List<ListingRow> rows = query(COLUMNS + FROM + w.sql() + orderBy(f.sort()) + " LIMIT ? OFFSET ?",
                w.argsWith(size, (long) page * size));
        long t = total == null ? 0 : total;
        return new PageResponse<>(rows, page, size, t, (int) ((t + size - 1) / size));
    }

    /** Todas las filas del filtro, por bloques (exportacion CSV). */
    @Transactional(readOnly = true)
    public void forEach(ListingFilter f, int max, Consumer<ListingRow> consumer) {
        Where w = where(f);
        int block = 500;
        for (int offset = 0; offset < max; offset += block) {
            List<ListingRow> rows = query(COLUMNS + FROM + w.sql() + orderBy(f.sort()) + " LIMIT ? OFFSET ?",
                    w.argsWith(Math.min(block, max - offset), offset));
            rows.forEach(consumer);
            if (rows.size() < block) {
                return;
            }
        }
    }

    private List<ListingRow> query(String sql, Object[] args) {
        Instant now = Instant.now(clock);
        boolean prices = access.canSeeCommercialTerms();
        List<ListingRow> rows = new ArrayList<>();
        List<UUID> ids = new ArrayList<>();
        jdbc.query(sql, rs -> {
            Instant created = instant(rs, "created_at");
            Instant closed = instant(rs, "closed_at");
            long days = Math.max(0, Duration.between(created, closed != null ? closed : now).toDays());
            var quantity = decimal(rs, "quantity");
            var committed = decimal(rs, "committed_quantity");
            UUID id = uuid(rs, "id");
            ids.add(id);
            rows.add(new ListingRow(id, rs.getString("listing_type"), rs.getString("product_type"),
                    rs.getString("variety"), rs.getString("quality"), quantity,
                    quantity == null || committed == null ? quantity : OversightSql.plain(quantity.subtract(committed)),
                    committed, rs.getString("unit"), rs.getString("price_mode"),
                    prices ? decimal(rs, "unit_price") : null, prices ? rs.getString("currency") : null,
                    uuid(rs, "participant_id"), rs.getString("display_name"), rs.getString("role"),
                    rs.getString("acting_capability"), rs.getString("location_description"),
                    nullableDouble(rs, "latitude"), nullableDouble(rs, "longitude"), created, closed,
                    rs.getString("status"), days, ageCategory(days), new ArrayList<>()));
        }, args);
        if (!ids.isEmpty()) {
            Map<UUID, List<String>> codes = new LinkedHashMap<>();
            jdbc.query("SELECT pll.listing_id, lot.code FROM product_listing_lots pll JOIN product_lots lot"
                    + " ON lot.id = pll.lot_id WHERE " + in("pll.listing_id", ids.size()) + " ORDER BY pll.item_order", rs -> {
                        codes.computeIfAbsent(uuid(rs, "listing_id"), k -> new ArrayList<>()).add(rs.getString("code"));
                    }, ids.toArray());
            rows.forEach(r -> r.lotCodes().addAll(codes.getOrDefault(r.id(), List.of())));
        }
        return rows;
    }

    /** Tipos de producto realmente existentes (lotes, publicaciones y acuerdos), para los filtros. */
    @Transactional(readOnly = true)
    public List<String> productTypes() {
        return jdbc.queryForList("SELECT product_type FROM product_lots UNION SELECT product_type FROM product_listings"
                + " UNION SELECT product_type FROM commercial_agreements ORDER BY 1", String.class);
    }
}
