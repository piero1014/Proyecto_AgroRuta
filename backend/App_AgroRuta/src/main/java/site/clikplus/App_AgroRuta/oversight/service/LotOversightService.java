package site.clikplus.App_AgroRuta.oversight.service;

import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.LOT_STAGE;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.LOT_STAGES;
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

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.repository.ProductLotRepository;
import site.clikplus.App_AgroRuta.lots.service.LotFamily;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql.DateRange;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql.Where;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.AgreementTrace;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.CarriedLot;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.DeliveryTrace;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.LotRef;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.LotRow;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.LotTraceability;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.MapPoint;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.Origin;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.Place;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.TimelineEntry;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.TrackPoint;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.TransportTrace;
import site.clikplus.App_AgroRuta.publicaccess.service.PublicTokenService;
import site.clikplus.App_AgroRuta.traceability.domain.EventLocation;
import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.service.LotHistoryService;
import site.clikplus.App_AgroRuta.traceability.service.LotHistoryService.HistoryEntry;

/**
 * Busqueda de lotes y reconstruccion de su trazabilidad para fiscalizacion (ADR-048). Todo proviene de registros
 * existentes: eventos del lote, operaciones de transporte con sus puntos GPS, entregas y acuerdos. Si falta un dato
 * se informa en {@code missingData}; nunca se interpolan posiciones ni se infieren actores.
 * <p>
 * Alcance de un lote: el propio lote, sus ancestros (hasta la separacion, como en el historial operativo) y todas
 * sus fracciones (sublotes), porque el destino de cada fraccion forma parte del destino del lote.
 */
@Service
public class LotOversightService {

    /** Maximo de puntos GPS por operacion en la respuesta de trazabilidad. */
    public static final int MAX_POINTS = 2000;
    private static final java.util.Map<String, String> SORTS = java.util.Map.of("createdAt", "l.created_at",
            "code", "l.code", "productType", "l.product_type", "producerName", "l.producer_name");

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final OversightAccess access;
    private final ProductLotRepository lots;
    private final LotHistoryService history;
    private final PublicTokenService tokens;

    public LotOversightService(JdbcTemplate jdbc, Clock clock, OversightAccess access, ProductLotRepository lots,
            LotHistoryService history, PublicTokenService tokens) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.access = access;
        this.lots = lots;
        this.history = history;
        this.tokens = tokens;
    }

    public record LotFilter(String q, String productType, String stage, Boolean original, LocalDate from, LocalDate to,
            String sort) {
    }

    private static final String INNER = "SELECT l.*, " + LOT_STAGE + " AS stage,"
            + " (SELECT COUNT(DISTINCT tol.transport_operation_id) FROM transport_operation_lots tol JOIN transport_operations o"
            + " ON o.id = tol.transport_operation_id WHERE o.status <> 'CANCELLED' AND (tol.lot_id = l.id OR"
            + " (l.parent_lot_id IS NULL AND tol.root_lot_id = l.id))) AS transport_count FROM product_lots l";

    private static final String FROM = " FROM (" + INNER + ") l LEFT JOIN participants rp ON rp.id = l.registered_by_participant_id"
            + " LEFT JOIN product_lots r ON r.id = l.root_lot_id";

    private static final String COLUMNS = "SELECT l.*, rp.display_name AS registrant_name, r.code AS root_code";

    private Where where(LotFilter f) {
        ValidationErrors errors = new ValidationErrors();
        List<String> stages = csv(f.stage());
        if (!LOT_STAGES.containsAll(stages)) {
            errors.add("stage", "valores permitidos: " + LOT_STAGES);
        }
        if (present(f.sort()) && !SORTS.containsKey(f.sort().split(",")[0].trim())) {
            errors.add("sort", "campos permitidos: " + new TreeSet<>(SORTS.keySet()));
        }
        errors.throwIfAny();
        Where w = new Where();
        if (!stages.isEmpty()) {
            w.add(in("l.stage", stages.size()), stages.toArray());
        }
        List<String> products = csv(f.productType());
        if (!products.isEmpty()) {
            w.add(in("l.product_type", products.size()), products.toArray());
        }
        if (f.original() != null) {
            w.add(f.original() ? "l.parent_lot_id IS NULL" : "l.parent_lot_id IS NOT NULL");
        }
        DateRange range = DateRange.optional(f.from(), f.to(), clock);
        if (range != null) {
            w.add("l.created_at >= ? AND l.created_at < ?", ts(range.start()), ts(range.end()));
        }
        if (present(f.q())) {
            String p = like(f.q());
            w.add("(LOWER(l.code) LIKE ? OR LOWER(l.producer_name) LIKE ? OR LOWER(l.product_type) LIKE ?"
                    + " OR LOWER(COALESCE(l.variety, '')) LIKE ? OR LOWER(l.location_description) LIKE ?"
                    + " OR LOWER(COALESCE(rp.display_name, '')) LIKE ?)", p, p, p, p, p, p);
        }
        return w;
    }

    private static String orderBy(String sort) {
        if (!present(sort)) {
            return " ORDER BY l.created_at DESC, l.code";
        }
        String[] parts = sort.split(",");
        String dir = parts.length > 1 && parts[1].trim().equalsIgnoreCase("asc") ? "ASC" : "DESC";
        return " ORDER BY " + SORTS.get(parts[0].trim()) + " " + dir + ", l.code";
    }

    @Transactional(readOnly = true)
    public PageResponse<LotRow> search(LotFilter f, int page, int size) {
        Paging.of(page, size, org.springframework.data.domain.Sort.unsorted());
        Where w = where(f);
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + FROM + w.sql(), Long.class, w.args().toArray());
        List<LotRow> rows = jdbc.query(COLUMNS + FROM + w.sql() + orderBy(f.sort()) + " LIMIT ? OFFSET ?",
                (rs, i) -> map(rs), w.argsWith(size, (long) page * size));
        long t = total == null ? 0 : total;
        return new PageResponse<>(rows, page, size, t, (int) ((t + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public void forEach(LotFilter f, int max, Consumer<LotRow> consumer) {
        Where w = where(f);
        jdbc.query(COLUMNS + FROM + w.sql() + orderBy(f.sort()) + " LIMIT ?", (rs, i) -> map(rs), w.argsWith(max))
                .forEach(consumer);
    }

    private LotRow row(UUID id) {
        List<LotRow> rows = jdbc.query(COLUMNS + FROM + " WHERE l.id = ?", (rs, i) -> map(rs), id);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("LOT_NOT_FOUND", "Lote no encontrado");
        }
        return rows.get(0);
    }

    /**
     * Busqueda exacta por codigo legible (p. ej. LOT-2026-000001), sin distinguir mayusculas. 404 si no existe.
     */
    @Transactional(readOnly = true)
    public LotRow byCode(String code) {
        List<UUID> ids = jdbc.queryForList("SELECT id FROM product_lots WHERE UPPER(code) = UPPER(?)", UUID.class,
                code == null ? "" : code.trim());
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("LOT_NOT_FOUND", "No existe un lote con ese codigo");
        }
        return row(ids.get(0));
    }

    private static LotRow map(ResultSet rs) throws SQLException {
        Object d1 = rs.getObject("production_date");
        Object d2 = rs.getObject("harvest_date");
        return new LotRow(uuid(rs, "id"), rs.getString("code"), rs.getString("product_type"), rs.getString("variety"),
                decimal(rs, "quantity"), decimal(rs, "available_quantity"), rs.getString("unit"),
                rs.getString("producer_name"), uuid(rs, "registered_by_participant_id"), rs.getString("registrant_name"),
                rs.getString("location_description"), nullableDouble(rs, "latitude"), nullableDouble(rs, "longitude"),
                d1 == null ? null : rs.getDate("production_date").toLocalDate(),
                d2 == null ? null : rs.getDate("harvest_date").toLocalDate(), instant(rs, "created_at"),
                uuid(rs, "parent_lot_id"), uuid(rs, "root_lot_id"), rs.getString("root_code"),
                rs.getObject("parent_lot_id") == null, rs.getString("stage"), rs.getLong("transport_count"));
    }

    // ------------------------------------------------------------------ trazabilidad

    @Transactional(readOnly = true)
    public LotTraceability traceability(UUID lotId) {
        LotRow row = row(lotId);
        ProductLot lot = lots.findById(lotId)
                .orElseThrow(() -> new ResourceNotFoundException("LOT_NOT_FOUND", "Lote no encontrado"));
        LotFamily family = history.familyOf(lot);
        List<ProductLot> ancestors = family.ancestorsOf(lot);
        List<ProductLot> descendants = new ArrayList<>();
        collectDescendants(family, lot.getId(), descendants);

        // Lotes cuyo destino forma parte del destino de este lote: el propio y sus fracciones.
        Set<UUID> scope = new LinkedHashSet<>();
        scope.add(lot.getId());
        descendants.forEach(d -> scope.add(d.getId()));
        Map<UUID, ProductLot> byId = new LinkedHashMap<>();
        ancestors.forEach(a -> byId.put(a.getId(), a));
        byId.put(lot.getId(), lot);
        descendants.forEach(d -> byId.put(d.getId(), d));

        // Linea temporal: historial del lote con ancestros (hasta la separacion) + historial de cada fraccion.
        Map<UUID, HistoryEntry> entries = new LinkedHashMap<>();
        history.history(lot, true).forEach(e -> entries.put(e.event().getId(), e));
        for (ProductLot d : descendants) {
            history.history(d, false).forEach(e -> entries.putIfAbsent(e.event().getId(), e));
        }
        Instant lotStart = lot.getCreatedAt();
        List<TransportTrace> transports = transports(scope, ancestors, lotStart);
        List<AgreementTrace> agreements = agreements(scope, ancestors, lotStart);
        Map<UUID, TransportTrace> opById = new LinkedHashMap<>();
        transports.forEach(t -> opById.put(t.id(), t));
        Map<UUID, AgreementTrace> agById = new LinkedHashMap<>();
        agreements.forEach(a -> agById.put(a.id(), a));

        List<TimelineEntry> timeline = entries.values().stream()
                .sorted(Comparator.comparing((HistoryEntry e) -> e.event().getOccurredAt())
                        .thenComparing(e -> e.event().getRecordedAt()).thenComparingInt(HistoryEntry::lotDepth))
                .map(e -> timelineEntry(e, opById, agById)).toList();

        Origin origin = origin(family.root());
        List<String> missing = new ArrayList<>();
        ProductLot root = family.root();
        if (root.getLatitude() == null || root.getLongitude() == null) {
            missing.add("Sin coordenadas de origen: solo se registró la descripción de la ubicación.");
        }
        if (root.getRegisteredByParticipantId() == null) {
            missing.add("Lote registrado antes de la autenticación: no se conoce la cuenta que lo registró.");
        }
        if (transports.isEmpty()) {
            missing.add("Sin operaciones de transporte registradas para este lote.");
        } else if (transports.stream().allMatch(t -> t.trackingPointCount() == 0)) {
            missing.add("Sin puntos GPS registrados: el recorrido se muestra solo con los eventos.");
        }
        if (transports.stream().anyMatch(t -> t.delivery() == null && !"CANCELLED".equals(t.status()))) {
            missing.add("Hay transportes sin entrega registrada.");
        }
        return new LotTraceability(Instant.now(clock), row, tokens.activePublicUrlFor(lot.getId()).orElse(null), origin,
                ancestors.stream().map(a -> ref(family, a)).toList(),
                descendants.stream().map(d -> ref(family, d)).toList(), timeline, transports, agreements, missing);
    }

    private static void collectDescendants(LotFamily family, UUID id, List<ProductLot> out) {
        for (ProductLot child : family.childrenOf(id)) {
            out.add(child);
            collectDescendants(family, child.getId(), out);
        }
    }

    private static LotRef ref(LotFamily family, ProductLot l) {
        return new LotRef(l.getId(), l.getCode(), l.getParentLotId(), family.depthOf(l), OversightSql.plain(l.getQuantity()),
                l.getUnit().name(), l.getCreatedAt());
    }

    private Origin origin(ProductLot root) {
        String name = null;
        String role = null;
        if (root.getRegisteredByParticipantId() != null) {
            List<String[]> r = jdbc.query("SELECT p.display_name, " + ROLE + " AS role FROM participants p"
                    + " LEFT JOIN participant_profiles pp ON pp.participant_id = p.id WHERE p.id = ?",
                    (rs, i) -> new String[] { rs.getString("display_name"), rs.getString("role") },
                    root.getRegisteredByParticipantId());
            if (!r.isEmpty()) {
                name = r.get(0)[0];
                role = r.get(0)[1];
            }
        }
        return new Origin(root.getProducerName(), root.getRegisteredByParticipantId(), name, role,
                new Place(root.getLocationDescription(), root.getLatitude(), root.getLongitude()),
                root.getProductionDate(), root.getHarvestDate(), root.getCreatedAt());
    }

    private static String stageOf(String type) {
        return switch (type) {
            case "LOT_REGISTERED", "PRODUCED", "HARVESTED" -> "ORIGIN";
            case "SALE_AGREED", "SALE_AGREEMENT_CANCELLED", "TRANSFERRED" -> "COMMERCE";
            case "DISPATCHED" -> "DISPATCH";
            case "IN_TRANSIT" -> "TRANSIT";
            case "MOVED" -> "MOVEMENT";
            case "RECEIVED" -> "RECEPTION";
            case "DELIVERED", "DELIVERY_REJECTED" -> "DELIVERY";
            case "SUBDIVIDED", "CREATED_FROM_SUBDIVISION", "CONSOLIDATED" -> "GENEALOGY";
            case "CORRECTION_RECORDED" -> "CORRECTION";
            default -> "OTHER";
        };
    }

    private static Place place(EventLocation l) {
        return l == null ? null : new Place(l.description(), l.latitude(), l.longitude());
    }

    private static TimelineEntry timelineEntry(HistoryEntry h, Map<UUID, TransportTrace> ops,
            Map<UUID, AgreementTrace> agreements) {
        LotEvent e = h.event();
        UUID related = e.getRelatedOperationId();
        String kind = null;
        String counterpart = null;
        if (related != null && ops.containsKey(related)) {
            kind = "TRANSPORT";
            counterpart = ops.get(related).carrierName();
        } else if (related != null && agreements.containsKey(related)) {
            kind = "COMMERCIAL_AGREEMENT";
            counterpart = agreements.get(related).buyerName();
        }
        String type = e.getEventType().name();
        return new TimelineEntry(e.getId(), e.getOccurredAt(), e.getRecordedAt(), stageOf(type), type,
                e.getDescription(), h.lotCode(), h.lotDepth(), e.getActorName(), e.getSource().name(),
                place(e.getLocation()), place(e.getFromLocation()), place(e.getToLocation()),
                OversightSql.plain(e.getQuantity()),
                e.getUnit() == null ? null : e.getUnit().name(), related, kind, counterpart, e.isPublicVisible());
    }

    /** Operaciones que llevan el lote o sus fracciones, mas las de sus ancestros anteriores a su separacion. */
    private List<TransportTrace> transports(Set<UUID> scope, List<ProductLot> ancestors, Instant lotStart) {
        List<Object> args = new ArrayList<>(scope);
        String cond = in("tol.lot_id", scope.size());
        if (!ancestors.isEmpty()) {
            cond = "(" + cond + " OR (" + in("tol.lot_id", ancestors.size()) + " AND o.created_at < ?))";
            ancestors.forEach(a -> args.add(a.getId()));
            args.add(ts(lotStart));
        }
        List<UUID> ids = jdbc.queryForList("SELECT DISTINCT o.id FROM transport_operations o JOIN transport_operation_lots tol"
                + " ON tol.transport_operation_id = o.id WHERE " + cond, UUID.class, args.toArray());
        List<TransportTrace> out = new ArrayList<>();
        if (ids.isEmpty()) {
            return out;
        }
        Map<UUID, List<CarriedLot>> carried = new LinkedHashMap<>();
        jdbc.query("SELECT transport_operation_id, lot_id, lot_code, quantity, unit FROM transport_operation_lots WHERE "
                + in("transport_operation_id", ids.size()) + " ORDER BY item_order", rs -> {
                    carried.computeIfAbsent(uuid(rs, "transport_operation_id"), k -> new ArrayList<>())
                            .add(new CarriedLot(uuid(rs, "lot_id"), rs.getString("lot_code"), decimal(rs, "quantity"),
                                    rs.getString("unit")));
                }, ids.toArray());
        Map<UUID, DeliveryTrace> deliveries = new LinkedHashMap<>();
        jdbc.query("SELECT d.transport_operation_id, d.receiver_participant_id, p.display_name, d.receiver_capability,"
                + " d.delivered_at, d.reception_status, d.observations,"
                + " (SELECT SUM(dl.delivered_quantity) FROM delivery_lots dl WHERE dl.delivery_id = d.id) AS delivered,"
                + " (SELECT SUM(dl.transported_quantity - dl.delivered_quantity) FROM delivery_lots dl WHERE dl.delivery_id = d.id) AS rejected,"
                + " (SELECT MIN(dl.unit) FROM delivery_lots dl WHERE dl.delivery_id = d.id) AS unit"
                + " FROM deliveries d JOIN participants p ON p.id = d.receiver_participant_id WHERE "
                + in("d.transport_operation_id", ids.size()), rs -> {
                    deliveries.put(uuid(rs, "transport_operation_id"), new DeliveryTrace(uuid(rs, "receiver_participant_id"),
                            rs.getString("display_name"), rs.getString("receiver_capability"), instant(rs, "delivered_at"),
                            rs.getString("reception_status"), decimal(rs, "delivered"), decimal(rs, "rejected"),
                            rs.getString("unit"), rs.getString("observations")));
                }, ids.toArray());
        jdbc.query("SELECT o.*, c.display_name AS carrier_name, s.display_name AS shipper_name,"
                + " (SELECT COUNT(*) FROM tracking_points tp WHERE tp.transport_operation_id = o.id) AS points"
                + " FROM transport_operations o JOIN participants c ON c.id = o.carrier_participant_id"
                + " JOIN participants s ON s.id = o.shipper_participant_id WHERE " + in("o.id", ids.size())
                + " ORDER BY o.created_at", rs -> {
                    UUID id = uuid(rs, "id");
                    long count = rs.getLong("points");
                    out.add(new TransportTrace(id, rs.getString("status"), uuid(rs, "carrier_participant_id"),
                            rs.getString("carrier_name"), uuid(rs, "shipper_participant_id"), rs.getString("shipper_name"),
                            rs.getString("origin_description"), rs.getString("destination_description"),
                            rs.getString("vehicle_plate"), rs.getString("vehicle_type"), rs.getString("driver_name"),
                            carried.getOrDefault(id, List.of()), instant(rs, "created_at"), instant(rs, "started_at"),
                            instant(rs, "arrived_at"), instant(rs, "delivered_at"), instant(rs, "completed_at"),
                            instant(rs, "cancelled_at"), count, count > MAX_POINTS, new ArrayList<>(), deliveries.get(id)));
                }, ids.toArray());
        for (TransportTrace t : out) {
            if (t.trackingPointCount() > 0) {
                t.trackingPoints().addAll(jdbc.query("SELECT latitude, longitude, captured_at, received_at,"
                        + " gps_accuracy_meters, source FROM tracking_points WHERE transport_operation_id = ?"
                        + " ORDER BY captured_at LIMIT ?", (rs, i) -> new TrackPoint(rs.getDouble("latitude"),
                                rs.getDouble("longitude"), instant(rs, "captured_at"), instant(rs, "received_at"),
                                nullableDouble(rs, "gps_accuracy_meters"), rs.getString("source")),
                        t.id(), MAX_POINTS));
            }
        }
        return out;
    }

    private List<AgreementTrace> agreements(Set<UUID> scope, List<ProductLot> ancestors, Instant lotStart) {
        List<Object> args = new ArrayList<>(scope);
        String cond = in("cl.lot_id", scope.size());
        if (!ancestors.isEmpty()) {
            cond = "(" + cond + " OR (" + in("cl.lot_id", ancestors.size()) + " AND ca.accepted_at < ?))";
            ancestors.forEach(a -> args.add(a.getId()));
            args.add(ts(lotStart));
        }
        boolean terms = access.canSeeCommercialTerms();
        Map<UUID, AgreementTrace> out = new LinkedHashMap<>();
        jdbc.query("SELECT ca.*, s.display_name AS seller_name, b.display_name AS buyer_name, cl.lot_id AS l_id,"
                + " cl.lot_code AS l_code, cl.quantity AS l_qty, cl.unit AS l_unit FROM commercial_agreements ca"
                + " JOIN commercial_agreement_lots cl ON cl.agreement_id = ca.id"
                + " JOIN participants s ON s.id = ca.seller_participant_id JOIN participants b ON b.id = ca.buyer_participant_id"
                + " WHERE " + cond + " ORDER BY ca.accepted_at", rs -> {
                    UUID id = uuid(rs, "id");
                    AgreementTrace a = out.computeIfAbsent(id, k -> {
                        try {
                            return new AgreementTrace(id, uuid(rs, "seller_participant_id"), rs.getString("seller_name"),
                                    rs.getString("seller_capability"), uuid(rs, "buyer_participant_id"),
                                    rs.getString("buyer_name"), rs.getString("buyer_capability"),
                                    rs.getString("product_type"), new ArrayList<>(), instant(rs, "accepted_at"),
                                    rs.getString("status"), terms ? decimal(rs, "unit_price") : null,
                                    terms ? decimal(rs, "total_amount") : null, terms ? rs.getString("currency") : null);
                        } catch (SQLException e) {
                            throw new IllegalStateException(e);
                        }
                    });
                    a.lots().add(new CarriedLot(uuid(rs, "l_id"), rs.getString("l_code"), decimal(rs, "l_qty"),
                            rs.getString("l_unit")));
                }, args.toArray());
        return new ArrayList<>(out.values());
    }

    // ------------------------------------------------------------------ mapa de supervision

    /**
     * Puntos con coordenadas registradas: origen de lotes originales, publicaciones activas y ultima posicion GPS de
     * transportes en curso. Coordenadas exactas (vista restringida a ADMIN/REGULATOR). Sin coordenadas, no aparece.
     */
    @Transactional(readOnly = true)
    public List<MapPoint> mapPoints(String kinds, String productType, int limit) {
        List<String> k = csv(kinds);
        List<String> products = csv(productType);
        Set<String> allowed = Set.of("LOT_ORIGIN", "OFFER", "NEED", "TRANSPORT");
        if (!allowed.containsAll(k)) {
            new ValidationErrors().add("kind", "valores permitidos: " + new TreeSet<>(allowed)).throwIfAny();
        }
        int max = Math.max(1, Math.min(limit, 2000));
        List<MapPoint> out = new ArrayList<>();
        String lp = products.isEmpty() ? "" : " AND " + in("l.product_type", products.size());
        if (k.isEmpty() || k.contains("LOT_ORIGIN")) {
            out.addAll(jdbc.query("SELECT l.id, l.code, l.product_type, l.latitude, l.longitude, l.created_at, l.location_description, "
                    + LOT_STAGE + " AS stage FROM product_lots l WHERE l.parent_lot_id IS NULL AND l.latitude IS NOT NULL"
                    + " AND l.longitude IS NOT NULL" + lp + " ORDER BY l.created_at DESC LIMIT ?",
                    (rs, i) -> new MapPoint("LOT_ORIGIN", uuid(rs, "id"), rs.getString("code"), rs.getString("product_type"),
                            rs.getDouble("latitude"), rs.getDouble("longitude"), rs.getString("stage"),
                            instant(rs, "created_at"), rs.getString("location_description")),
                    withList(products, max)));
        }
        for (String kind : List.of("OFFER", "NEED")) {
            if (k.isEmpty() || k.contains(kind)) {
                out.addAll(jdbc.query("SELECT l.id, l.product_type, l.latitude, l.longitude, l.created_at, l.status,"
                        + " l.location_description, p.display_name FROM product_listings l JOIN participants p ON p.id = l.participant_id"
                        + " WHERE l.status = 'ACTIVE' AND l.listing_type = ? AND l.latitude IS NOT NULL AND l.longitude IS NOT NULL" + lp
                        + " ORDER BY l.created_at DESC LIMIT ?",
                        (rs, i) -> new MapPoint(kind, uuid(rs, "id"), rs.getString("display_name"),
                                rs.getString("product_type"), rs.getDouble("latitude"), rs.getDouble("longitude"),
                                rs.getString("status"), instant(rs, "created_at"), rs.getString("location_description")),
                        withPrefixAndList("OFFER".equals(kind) ? "OFFER" : "PURCHASE_REQUEST", products, max)));
            }
        }
        if (k.isEmpty() || k.contains("TRANSPORT")) {
            out.addAll(jdbc.query("SELECT o.id, o.status, o.cargo_description, o.destination_description, c.display_name,"
                    + " tp.latitude, tp.longitude, tp.captured_at FROM transport_operations o"
                    + " JOIN participants c ON c.id = o.carrier_participant_id"
                    + " JOIN tracking_points tp ON tp.transport_operation_id = o.id"
                    + " WHERE o.status IN ('IN_TRANSIT', 'ARRIVED') AND tp.captured_at = (SELECT MAX(t2.captured_at)"
                    + " FROM tracking_points t2 WHERE t2.transport_operation_id = o.id) ORDER BY tp.captured_at DESC LIMIT ?",
                    (rs, i) -> new MapPoint("TRANSPORT", uuid(rs, "id"), rs.getString("display_name"),
                            rs.getString("cargo_description"), rs.getDouble("latitude"), rs.getDouble("longitude"),
                            rs.getString("status"), instant(rs, "captured_at"),
                            "Destino: " + rs.getString("destination_description")),
                    max));
        }
        return out;
    }

    private static Object[] withList(List<String> list, Object last) {
        List<Object> a = new ArrayList<>(list);
        a.add(last);
        return a.toArray();
    }

    private static Object[] withPrefixAndList(Object first, List<String> list, Object last) {
        List<Object> a = new ArrayList<>();
        a.add(first);
        a.addAll(list);
        a.add(last);
        return a.toArray();
    }
}
