package site.clikplus.App_AgroRuta.administration.service;

import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.LIMA;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.ts;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;

/**
 * Gestion de datos antiguos (ADR-049). Analisis del modelo (V1-V7):
 * <ul>
 * <li>Lotes, eventos de lote, operaciones de transporte, puntos GPS, observaciones, entregas y acuerdos comerciales y
 * logisticos reconstruyen la trazabilidad o son el registro de lo acordado: <b>protegidos</b>, nunca se borran desde
 * aqui (se informan solo como conteo).</li>
 * <li>Negociaciones terminadas sin acuerdo (REJECTED, CANCELLED, EXPIRED) y sus propuestas: ninguna otra tabla las
 * referencia y no intervienen en la trazabilidad. <b>Eliminables</b>.</li>
 * <li>Publicaciones cerradas (CLOSED) que nunca generaron acuerdos y sin negociaciones restantes: sus filas de lotes
 * (product_listing_lots) solo las referencian los acuerdos, que no existen. <b>Eliminables</b>.</li>
 * </ul>
 * La eliminacion es fisica e irreversible, exige que la fecha limite tenga al menos {@code minAgeDays} de
 * antiguedad, que el total coincida con la vista previa confirmada y queda registrada en la auditoria.
 */
@Service
public class DataRetentionService {

    public static final String ENDED_NEGOTIATIONS = "ENDED_NEGOTIATIONS";
    public static final String CLOSED_PRODUCT_LISTINGS = "CLOSED_PRODUCT_LISTINGS";
    public static final String CLOSED_TRANSPORT_LISTINGS = "CLOSED_TRANSPORT_LISTINGS";
    public static final List<String> CATEGORIES = List.of(ENDED_NEGOTIATIONS, CLOSED_PRODUCT_LISTINGS,
            CLOSED_TRANSPORT_LISTINGS);

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final int minAgeDays;

    public DataRetentionService(JdbcTemplate jdbc, Clock clock, AuditService audit,
            @Value("${agroruta.retention.min-age-days:30}") int minAgeDays) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.minAgeDays = minAgeDays;
    }

    public record Category(String key, String label, long count, boolean deletable, String reason) {
    }

    public record Preview(LocalDate before, LocalDate latestAllowed, int minAgeDays, List<String> selected,
            List<Category> deletable, List<Category> protectedData, long total) {
    }

    public record PurgeResult(LocalDate before, Map<String, Long> deleted, long total, String auditId) {
    }

    private static final String ENDED = "('REJECTED', 'CANCELLED', 'EXPIRED')";

    /** Negociacion eliminable (alias n): terminada sin acuerdo antes de la fecha. Un parametro: before. */
    private static String negotiationEligible(String n) {
        return n + ".status IN " + ENDED + " AND " + n + ".closed_at < ?"
                + " AND NOT EXISTS (SELECT 1 FROM commercial_agreements ca WHERE ca.negotiation_id = " + n + ".id)"
                + " AND NOT EXISTS (SELECT 1 FROM logistics_agreements la WHERE la.negotiation_id = " + n + ".id)";
    }

    /** Sin negociaciones que vayan a quedar (las eliminables solo cuentan si su categoria esta incluida). */
    private static String noRemainingNegotiations(String column, String listing, boolean negotiationsIncluded) {
        return "NOT EXISTS (SELECT 1 FROM negotiations n2 WHERE n2." + column + " = " + listing + ".id"
                + (negotiationsIncluded ? " AND NOT (" + negotiationEligible("n2") + ")" : "") + ")";
    }

    private String productListingsSql(boolean negotiationsIncluded) {
        return " FROM product_listings pl WHERE pl.status = 'CLOSED' AND pl.closed_at < ?"
                + " AND NOT EXISTS (SELECT 1 FROM commercial_agreements ca WHERE ca.listing_id = pl.id)"
                + " AND " + noRemainingNegotiations("product_listing_id", "pl", negotiationsIncluded);
    }

    private String transportListingsSql(boolean negotiationsIncluded) {
        return " FROM transport_listings tl WHERE tl.status = 'CLOSED' AND tl.closed_at < ?"
                + " AND NOT EXISTS (SELECT 1 FROM logistics_agreements la WHERE la.transport_listing_id = tl.id)"
                + " AND " + noRemainingNegotiations("transport_listing_id", "tl", negotiationsIncluded);
    }

    private static Object[] params(Timestamp before, boolean negotiationsIncluded) {
        return negotiationsIncluded ? new Object[] { before, before } : new Object[] { before };
    }

    private List<String> validate(LocalDate before, List<String> categories) {
        ValidationErrors errors = new ValidationErrors();
        LocalDate latest = latestAllowed();
        if (before == null) {
            errors.add("before", "obligatorio");
        } else if (before.isAfter(latest)) {
            errors.add("before", "debe ser una fecha con al menos " + minAgeDays + " dias de antiguedad (maximo " + latest + ")");
        }
        List<String> selected = categories == null || categories.isEmpty() ? CATEGORIES
                : categories.stream().distinct().toList();
        if (!CATEGORIES.containsAll(selected)) {
            errors.add("categories", "valores permitidos: " + CATEGORIES);
        }
        errors.throwIfAny();
        return selected;
    }

    private LocalDate latestAllowed() {
        return LocalDate.now(clock.withZone(LIMA)).minusDays(minAgeDays);
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    @Transactional(readOnly = true)
    public Preview preview(LocalDate before, List<String> categories) {
        List<String> selected = validate(before, categories);
        Timestamp t = ts(before.atStartOfDay(LIMA).toInstant());
        boolean neg = selected.contains(ENDED_NEGOTIATIONS);
        Map<String, Long> counts = counts(t, selected);
        List<Category> deletable = new ArrayList<>();
        deletable.add(new Category(ENDED_NEGOTIATIONS, "Negociaciones terminadas sin acuerdo (rechazadas, canceladas o vencidas) y sus propuestas",
                counts.getOrDefault(ENDED_NEGOTIATIONS, 0L), true, "No intervienen en la trazabilidad ni en ningún acuerdo."));
        deletable.add(new Category(CLOSED_PRODUCT_LISTINGS, "Publicaciones de productos cerradas que nunca generaron acuerdos",
                counts.getOrDefault(CLOSED_PRODUCT_LISTINGS, 0L), true,
                neg ? "Sin acuerdos y sin negociaciones que vayan a quedar." : "Sin acuerdos ni negociaciones."));
        deletable.add(new Category(CLOSED_TRANSPORT_LISTINGS, "Publicaciones de transporte cerradas que nunca generaron acuerdos",
                counts.getOrDefault(CLOSED_TRANSPORT_LISTINGS, 0L), true,
                neg ? "Sin acuerdos y sin negociaciones que vayan a quedar." : "Sin acuerdos ni negociaciones."));
        String trace = "Necesario para reconstruir la trazabilidad: no se elimina.";
        List<Category> protectedData = List.of(
                new Category("LOTS", "Lotes y sublotes", count("SELECT COUNT(*) FROM product_lots WHERE created_at < ?", t), false, trace),
                new Category("LOT_EVENTS", "Eventos de trazabilidad de lotes", count("SELECT COUNT(*) FROM lot_events WHERE occurred_at < ?", t), false, trace),
                new Category("TRANSPORT_OPERATIONS", "Operaciones de transporte", count("SELECT COUNT(*) FROM transport_operations WHERE created_at < ?", t), false, trace),
                new Category("TRACKING_POINTS", "Puntos GPS", count("SELECT COUNT(*) FROM tracking_points WHERE captured_at < ?", t), false, trace),
                new Category("DELIVERIES", "Entregas", count("SELECT COUNT(*) FROM deliveries WHERE delivered_at < ?", t), false, trace),
                new Category("COMMERCIAL_AGREEMENTS", "Acuerdos comerciales", count("SELECT COUNT(*) FROM commercial_agreements WHERE accepted_at < ?", t), false,
                        "Registro de lo acordado y de la propiedad comercial del lote: no se elimina."),
                new Category("LOGISTICS_AGREEMENTS", "Acuerdos logísticos", count("SELECT COUNT(*) FROM logistics_agreements WHERE accepted_at < ?", t), false,
                        "Registro del servicio de transporte acordado: no se elimina."),
                new Category("AUDIT_LOG", "Bitácora de auditoría", count("SELECT COUNT(*) FROM admin_audit_log WHERE occurred_at < ?", t), false,
                        "La auditoría no se puede eliminar."));
        long total = selected.stream().mapToLong(k -> counts.getOrDefault(k, 0L)).sum();
        return new Preview(before, latestAllowed(), minAgeDays, selected, deletable, protectedData, total);
    }

    private Map<String, Long> counts(Timestamp t, List<String> selected) {
        boolean neg = selected.contains(ENDED_NEGOTIATIONS);
        Map<String, Long> c = new LinkedHashMap<>();
        c.put(ENDED_NEGOTIATIONS, count("SELECT COUNT(*) FROM negotiations n WHERE " + negotiationEligible("n"), t));
        c.put(CLOSED_PRODUCT_LISTINGS, count("SELECT COUNT(*)" + productListingsSql(neg), params(t, neg)));
        c.put(CLOSED_TRANSPORT_LISTINGS, count("SELECT COUNT(*)" + transportListingsSql(neg), params(t, neg)));
        return c;
    }

    /**
     * Elimina en una transaccion, en orden de dependencias. Si el total difiere de la vista previa confirmada
     * (los datos cambiaron), no elimina nada (409 RETENTION_PREVIEW_CHANGED).
     */
    @Transactional
    public PurgeResult purge(LocalDate before, List<String> categories, long expectedTotal) {
        List<String> selected = validate(before, categories);
        Timestamp t = ts(before.atStartOfDay(LIMA).toInstant());
        Map<String, Long> counts = counts(t, selected);
        long total = selected.stream().mapToLong(k -> counts.getOrDefault(k, 0L)).sum();
        if (total != expectedTotal) {
            throw new BusinessConflictException("RETENTION_PREVIEW_CHANGED",
                    "Los registros cambiaron desde la vista previa (" + expectedTotal + " confirmados, " + total
                            + " actuales). Vuelva a buscar y confirme.", List.of());
        }
        Map<String, Long> deleted = new LinkedHashMap<>();
        Set<String> sel = Set.copyOf(selected);
        boolean neg = sel.contains(ENDED_NEGOTIATIONS);
        if (neg) {
            jdbc.update("DELETE FROM negotiation_proposals WHERE negotiation_id IN (SELECT n.id FROM negotiations n WHERE "
                    + negotiationEligible("n") + ")", t);
            deleted.put(ENDED_NEGOTIATIONS, (long) jdbc.update("DELETE FROM negotiations WHERE id IN (SELECT n.id FROM ("
                    + "SELECT n.id FROM negotiations n WHERE " + negotiationEligible("n") + ") n)", t));
        }
        // Tras borrar las negociaciones, una publicacion eliminable ya no tiene ninguna.
        if (sel.contains(CLOSED_PRODUCT_LISTINGS)) {
            String ids = "SELECT pl.id" + productListingsSql(false);
            jdbc.update("DELETE FROM product_listing_lots WHERE listing_id IN (" + ids + ")", t);
            deleted.put(CLOSED_PRODUCT_LISTINGS, (long) jdbc.update("DELETE FROM product_listings WHERE id IN (SELECT x.id FROM ("
                    + ids + ") x)", t));
        }
        if (sel.contains(CLOSED_TRANSPORT_LISTINGS)) {
            deleted.put(CLOSED_TRANSPORT_LISTINGS, (long) jdbc.update("DELETE FROM transport_listings WHERE id IN (SELECT x.id FROM ("
                    + "SELECT tl.id" + transportListingsSql(false) + ") x)", t));
        }
        long done = deleted.values().stream().mapToLong(Long::longValue).sum();
        String auditId = audit.record("DATA_PURGE", "DATA_RETENTION", before.toString(),
                "before=" + before + "; categories=" + selected + "; deleted=" + deleted + "; previewTotal=" + expectedTotal)
                .id().toString();
        return new PurgeResult(before, deleted, done, auditId);
    }

    public Instant cutoff(LocalDate before) {
        return before.atStartOfDay(LIMA).toInstant();
    }
}
