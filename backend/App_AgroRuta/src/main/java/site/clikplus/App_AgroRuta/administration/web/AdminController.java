package site.clikplus.App_AgroRuta.administration.web;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import site.clikplus.App_AgroRuta.administration.service.AuditService;
import site.clikplus.App_AgroRuta.administration.service.AuditService.AuditEntry;
import site.clikplus.App_AgroRuta.administration.service.DataRetentionService;
import site.clikplus.App_AgroRuta.administration.service.DataRetentionService.Preview;
import site.clikplus.App_AgroRuta.administration.service.DataRetentionService.PurgeResult;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql;

/** Gestion exclusiva del administrador (SecurityConfig: /api/v1/admin/** solo ADMIN), ADR-049. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AuditService audit;
    private final DataRetentionService retention;

    public AdminController(AuditService audit, DataRetentionService retention) {
        this.audit = audit;
        this.retention = retention;
    }

    @GetMapping("/audit-log")
    public PageResponse<AuditEntry> auditLog(@RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return audit.search(action, from, to, page, size);
    }

    @GetMapping("/data-retention/preview")
    public Preview preview(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate before,
            @RequestParam(required = false) String categories) {
        return retention.preview(before, OversightSql.csv(categories));
    }

    /**
     * Eliminacion confirmada. expectedTotal = total de la vista previa que el administrador confirmo; confirm debe
     * ser true (la interfaz muestra el aviso de accion irreversible).
     */
    public record PurgeRequest(@NotNull LocalDate before, List<String> categories,
            @NotNull @PositiveOrZero Long expectedTotal,
            @NotNull @AssertTrue(message = "debe confirmar la eliminacion irreversible") Boolean confirm) {
    }

    @PostMapping("/data-retention/purge")
    public PurgeResult purge(@Valid @RequestBody PurgeRequest request) {
        return retention.purge(request.before(), request.categories() == null ? List.of()
                : request.categories().stream().map(String::trim).map(s -> s.toUpperCase(java.util.Locale.ROOT)).toList(),
                request.expectedTotal());
    }
}
