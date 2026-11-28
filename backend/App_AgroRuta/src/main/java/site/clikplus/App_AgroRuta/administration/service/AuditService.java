package site.clikplus.App_AgroRuta.administration.service;

import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.in;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.instant;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.present;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.ts;
import static site.clikplus.App_AgroRuta.oversight.service.OversightSql.uuid;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql.DateRange;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql.Where;
import site.clikplus.App_AgroRuta.security.service.Actor;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;

/**
 * Bitacora de auditoria de la plataforma web (ADR-049): quien, que, cuando y sobre que registro. Solo se inserta;
 * no hay endpoint de modificacion ni de borrado, y la gestion de datos antiguos no la incluye.
 */
@Service
public class AuditService {

    public static final List<String> ACTIONS = List.of("EXPORT", "DATA_PURGE", "USER_CREATED", "USER_STATUS_CHANGED",
            "PARTICIPANT_CREATED");

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final CurrentActor currentActor;

    public AuditService(JdbcTemplate jdbc, Clock clock, CurrentActor currentActor) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.currentActor = currentActor;
    }

    public record AuditEntry(UUID id, Instant occurredAt, UUID userId, String username, String role, String action,
            String entityType, String entityId, String details) {
    }

    /** Registra la accion del usuario autenticado (sin autenticacion, en pruebas de dominio, como "sistema"). */
    @Transactional(propagation = Propagation.REQUIRED)
    public AuditEntry record(String action, String entityType, String entityId, String details) {
        Actor actor = currentActor.get().orElse(null);
        AuditEntry e = new AuditEntry(UUID.randomUUID(), Instant.now(clock), actor == null ? null : actor.userId(),
                actor == null ? "sistema" : actor.username(), actor == null ? "SYSTEM" : actor.role().name(), action,
                entityType, entityId, details == null ? null : details.length() > 2000 ? details.substring(0, 2000) : details);
        jdbc.update("INSERT INTO admin_audit_log (id, occurred_at, user_id, username, role, action, entity_type, entity_id,"
                + " details) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", e.id(), ts(e.occurredAt()), e.userId(), e.username(),
                e.role(), e.action(), e.entityType(), e.entityId(), e.details());
        return e;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEntry> search(String action, LocalDate from, LocalDate to, int page, int size) {
        Paging.of(page, size, org.springframework.data.domain.Sort.unsorted());
        Where w = new Where();
        List<String> actions = OversightSql.csv(action);
        if (!actions.isEmpty()) {
            w.add(in("action", actions.size()), actions.toArray());
        }
        DateRange r = DateRange.optional(from, to, clock);
        if (r != null) {
            w.add("occurred_at >= ? AND occurred_at < ?", ts(r.start()), ts(r.end()));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log" + w.sql(), Long.class, w.args().toArray());
        List<AuditEntry> rows = jdbc.query("SELECT * FROM admin_audit_log" + w.sql()
                + " ORDER BY occurred_at DESC, id LIMIT ? OFFSET ?", (rs, i) -> new AuditEntry(uuid(rs, "id"),
                        instant(rs, "occurred_at"), uuid(rs, "user_id"), rs.getString("username"), rs.getString("role"),
                        rs.getString("action"), rs.getString("entity_type"), rs.getString("entity_id"),
                        rs.getString("details")), w.argsWith(size, (long) page * size));
        long t = total == null ? 0 : total;
        return new PageResponse<>(rows, page, size, t, (int) ((t + size - 1) / size));
    }

    static String describe(String label, Object value) {
        return value == null || (value instanceof String s && !present(s)) ? "" : label + "=" + value + "; ";
    }
}
