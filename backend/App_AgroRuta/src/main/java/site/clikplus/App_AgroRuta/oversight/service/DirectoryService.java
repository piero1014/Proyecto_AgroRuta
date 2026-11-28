package site.clikplus.App_AgroRuta.oversight.service;

import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.ROLE;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.decimal;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.instant;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.like;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.nullableDouble;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.present;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.uuid;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql.Where;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ParticipantRow;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ParticipantStats;

/**
 * Directorio de actores (productores, transportistas y acopiadores) con sus contadores de actividad (ADR-048).
 * Los contadores son subconsultas COUNT por participante (solo la pagina pedida). Nunca se devuelven telefono ni
 * correo; el documento se entrega enmascarado y solo al administrador.
 */
@Service
public class DirectoryService {

    private static final Set<String> ROLES = Set.of("PRODUCER", "CARRIER", "COLLECTOR");
    private static final Map<String, String> SORTS = Map.of("displayName", "p.display_name",
            "registeredAt", "p.registered_at", "status", "p.status", "location", "pp.location_description");

    private static final String FROM = " FROM participants p LEFT JOIN participant_profiles pp ON pp.participant_id = p.id";

    private static final String COLUMNS = "SELECT p.id, p.display_name, p.participant_type, p.status, p.registered_at, "
            + ROLE + " AS role, pp.participant_id AS profile_id, pp.location_description, pp.operation_zone, pp.latitude,"
            + " pp.longitude, pp.document_type, pp.document_number, pp.business_type, pp.main_products, pp.vehicle_type,"
            + " pp.vehicle_capacity, pp.vehicle_capacity_unit,"
            + " (SELECT COUNT(*) FROM product_lots x WHERE x.registered_by_participant_id = p.id AND x.parent_lot_id IS NULL) AS s_lots,"
            + " (SELECT COUNT(*) FROM product_listings x WHERE x.participant_id = p.id AND x.listing_type = 'OFFER') AS s_offers,"
            + " (SELECT COUNT(*) FROM product_listings x WHERE x.participant_id = p.id AND x.listing_type = 'OFFER' AND x.status = 'ACTIVE') AS s_offers_active,"
            + " (SELECT COUNT(*) FROM commercial_agreements x WHERE x.seller_participant_id = p.id) AS s_sales,"
            + " (SELECT COUNT(*) FROM product_listings x WHERE x.participant_id = p.id AND x.listing_type = 'PURCHASE_REQUEST') AS s_needs,"
            + " (SELECT COUNT(*) FROM product_listings x WHERE x.participant_id = p.id AND x.listing_type = 'PURCHASE_REQUEST' AND x.status = 'ACTIVE') AS s_needs_active,"
            + " (SELECT COUNT(*) FROM commercial_agreements x WHERE x.buyer_participant_id = p.id) AS s_purchases,"
            + " (SELECT COUNT(*) FROM transport_operations x WHERE x.carrier_participant_id = p.id AND x.status = 'COMPLETED') AS s_tr_done,"
            + " (SELECT COUNT(*) FROM transport_operations x WHERE x.carrier_participant_id = p.id AND x.status NOT IN ('COMPLETED', 'CANCELLED')) AS s_tr_active,"
            + " (SELECT COUNT(*) FROM transport_listings x WHERE x.participant_id = p.id AND x.listing_type = 'TRANSPORT_REQUEST') AS s_tr_requests,"
            + " (SELECT MAX(x.created_at) FROM product_listings x WHERE x.participant_id = p.id) AS a1,"
            + " (SELECT MAX(x.created_at) FROM negotiations x WHERE x.requester_participant_id = p.id OR x.recipient_participant_id = p.id) AS a2,"
            + " (SELECT MAX(x.updated_at) FROM transport_operations x WHERE x.carrier_participant_id = p.id OR x.shipper_participant_id = p.id) AS a3,"
            + " (SELECT MAX(x.created_at) FROM product_lots x WHERE x.registered_by_participant_id = p.id) AS a4";

    private final JdbcTemplate jdbc;
    private final OversightAccess access;

    public DirectoryService(JdbcTemplate jdbc, OversightAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    public record ParticipantFilter(String role, String status, String q, String sort) {
    }

    private Where where(ParticipantFilter f) {
        ValidationErrors errors = new ValidationErrors();
        String role = present(f.role()) ? f.role().trim().toUpperCase(Locale.ROOT) : null;
        if (role != null && !ROLES.contains(role)) {
            errors.add("role", "valores permitidos: PRODUCER, CARRIER, COLLECTOR");
        }
        String status = present(f.status()) ? f.status().trim().toUpperCase(Locale.ROOT) : null;
        if (status != null && !Set.of("ACTIVE", "INACTIVE").contains(status)) {
            errors.add("status", "valores permitidos: ACTIVE, INACTIVE");
        }
        if (present(f.sort()) && !SORTS.containsKey(f.sort().split(",")[0].trim())) {
            errors.add("sort", "campos permitidos: " + new TreeSet<>(SORTS.keySet()));
        }
        errors.throwIfAny();
        Where w = new Where();
        if (role != null) {
            w.add(ROLE + " = ?", role);
        }
        if (status != null) {
            w.add("p.status = ?", status);
        }
        if (present(f.q())) {
            String p = like(f.q());
            w.add("(LOWER(p.display_name) LIKE ? OR LOWER(COALESCE(pp.location_description, '')) LIKE ?"
                    + " OR LOWER(COALESCE(pp.operation_zone, '')) LIKE ?)", p, p, p);
        }
        return w;
    }

    private static String orderBy(String sort) {
        if (!present(sort)) {
            return " ORDER BY p.display_name ASC, p.id";
        }
        String[] parts = sort.split(",");
        String dir = parts.length > 1 && parts[1].trim().equalsIgnoreCase("desc") ? "DESC" : "ASC";
        return " ORDER BY " + SORTS.get(parts[0].trim()) + " " + dir + ", p.id";
    }

    @Transactional(readOnly = true)
    public PageResponse<ParticipantRow> search(ParticipantFilter f, int page, int size) {
        Paging.of(page, size, org.springframework.data.domain.Sort.unsorted());
        Where w = where(f);
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + FROM + w.sql(), Long.class, w.args().toArray());
        List<ParticipantRow> rows = jdbc.query(COLUMNS + FROM + w.sql() + orderBy(f.sort()) + " LIMIT ? OFFSET ?",
                (rs, i) -> map(rs), w.argsWith(size, (long) page * size));
        long t = total == null ? 0 : total;
        return new PageResponse<>(rows, page, size, t, (int) ((t + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public void forEach(ParticipantFilter f, int max, Consumer<ParticipantRow> consumer) {
        Where w = where(f);
        jdbc.query(COLUMNS + FROM + w.sql() + orderBy(f.sort()) + " LIMIT ?", (rs, i) -> map(rs), w.argsWith(max))
                .forEach(consumer);
    }

    @Transactional(readOnly = true)
    public ParticipantRow get(UUID id) {
        List<ParticipantRow> rows = jdbc.query(COLUMNS + FROM + " WHERE p.id = ?", (rs, i) -> map(rs), id);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("PARTICIPANT_NOT_FOUND", "Participante no encontrado");
        }
        return rows.get(0);
    }

    private ParticipantRow map(java.sql.ResultSet rs) throws java.sql.SQLException {
        String products = rs.getString("main_products");
        Instant last = Stream.of(instant(rs, "a1"), instant(rs, "a2"), instant(rs, "a3"), instant(rs, "a4"))
                .filter(java.util.Objects::nonNull).max(Instant::compareTo).orElse(null);
        ParticipantStats stats = new ParticipantStats(rs.getLong("s_lots"), rs.getLong("s_offers"),
                rs.getLong("s_offers_active"), rs.getLong("s_sales"), rs.getLong("s_needs"),
                rs.getLong("s_needs_active"), rs.getLong("s_purchases"), rs.getLong("s_tr_done"),
                rs.getLong("s_tr_active"), rs.getLong("s_tr_requests"), last);
        return new ParticipantRow(uuid(rs, "id"), rs.getString("display_name"), rs.getString("role"),
                rs.getString("participant_type"), rs.getString("status"), instant(rs, "registered_at"),
                rs.getString("location_description"), rs.getString("operation_zone"), nullableDouble(rs, "latitude"),
                nullableDouble(rs, "longitude"),
                access.canSeeMaskedDocument()
                        ? OversightAccess.maskDocument(rs.getString("document_type"), rs.getString("document_number"))
                        : null,
                rs.getString("business_type"),
                products == null || products.isBlank() ? List.of()
                        : Arrays.stream(products.split(";")).map(String::trim).filter(s -> !s.isEmpty()).toList(),
                rs.getString("vehicle_type"), decimal(rs, "vehicle_capacity"), rs.getString("vehicle_capacity_unit"),
                rs.getObject("profile_id") != null, stats);
    }
}
