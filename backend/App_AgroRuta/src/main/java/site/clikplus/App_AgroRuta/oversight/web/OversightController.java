package site.clikplus.App_AgroRuta.oversight.web;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;
import site.clikplus.App_AgroRuta.common.web.PageResponse;
import site.clikplus.App_AgroRuta.oversight.service.ActivityService;
import site.clikplus.App_AgroRuta.oversight.service.ActivityService.ActivityFilter;
import site.clikplus.App_AgroRuta.oversight.service.DashboardService;
import site.clikplus.App_AgroRuta.oversight.service.DirectoryService;
import site.clikplus.App_AgroRuta.oversight.service.DirectoryService.ParticipantFilter;
import site.clikplus.App_AgroRuta.oversight.service.ExportService;
import site.clikplus.App_AgroRuta.oversight.service.ListingOversightService;
import site.clikplus.App_AgroRuta.oversight.service.ListingOversightService.ListingFilter;
import site.clikplus.App_AgroRuta.oversight.service.LotOversightService;
import site.clikplus.App_AgroRuta.oversight.service.LotOversightService.LotFilter;
import site.clikplus.App_AgroRuta.oversight.service.OversightSql;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ActivityRow;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ActivitySummary;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.Dashboard;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ListingRow;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.LotRow;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.LotTraceability;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.MapPoint;
import site.clikplus.App_AgroRuta.oversight.web.dto.OversightDtos.ParticipantRow;

/**
 * Supervision de solo lectura para ADMIN y REGULATOR (fiscalizador), ADR-048. SecurityConfig restringe la ruta;
 * OversightAccess recorta precios y documento para el fiscalizador. La unica escritura es la auditoria de las
 * exportaciones.
 */
@RestController
@RequestMapping("/api/v1/oversight")
public class OversightController {

    private final DashboardService dashboard;
    private final ListingOversightService listings;
    private final DirectoryService directory;
    private final ActivityService activity;
    private final LotOversightService lots;
    private final ExportService export;
    private final Clock clock;

    public OversightController(DashboardService dashboard, ListingOversightService listings, DirectoryService directory,
            ActivityService activity, LotOversightService lots, ExportService export, Clock clock) {
        this.dashboard = dashboard;
        this.listings = listings;
        this.directory = directory;
        this.activity = activity;
        this.lots = lots;
        this.export = export;
        this.clock = clock;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String productType) {
        return dashboard.dashboard(from, to, productType);
    }

    @GetMapping("/product-types")
    public List<String> productTypes() {
        return listings.productTypes();
    }

    // ------------------------------------------------------------------ publicaciones

    private static ListingFilter listingFilter(String listingType, String productType, String status, String age,
            LocalDate from, LocalDate to, String q, UUID participantId, String sort) {
        return new ListingFilter(listingType, productType, status, age, from, to, q, participantId, sort);
    }

    @GetMapping("/listings")
    public PageResponse<ListingRow> listings(@RequestParam(required = false) String listingType,
            @RequestParam(required = false) String productType, @RequestParam(required = false) String status,
            @RequestParam(required = false) String age,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q, @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) String sort, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return listings.search(listingFilter(listingType, productType, status, age, from, to, q, participantId, sort),
                page, size);
    }

    // ------------------------------------------------------------------ participantes

    @GetMapping("/participants")
    public PageResponse<ParticipantRow> participants(@RequestParam(required = false) String role,
            @RequestParam(required = false) String status, @RequestParam(required = false) String q,
            @RequestParam(required = false) String sort, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return directory.search(new ParticipantFilter(role, status, q, sort), page, size);
    }

    @GetMapping("/participants/{id}")
    public ParticipantRow participant(@PathVariable UUID id) {
        return directory.get(id);
    }

    // ------------------------------------------------------------------ historial

    private static ActivityFilter activityFilter(LocalDate from, LocalDate to, String category, String type,
            String productType, UUID participantId, String lotCode, String q) {
        return new ActivityFilter(from, to, category, type, productType, participantId, lotCode, q);
    }

    @GetMapping("/activity")
    public PageResponse<ActivityRow> activity(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String category, @RequestParam(required = false) String type,
            @RequestParam(required = false) String productType, @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) String lotCode, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return activity.search(activityFilter(from, to, category, type, productType, participantId, lotCode, q), page, size);
    }

    @GetMapping("/activity/summary")
    public ActivitySummary activitySummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String category, @RequestParam(required = false) String type,
            @RequestParam(required = false) String productType, @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) String lotCode, @RequestParam(required = false) String q) {
        return activity.summary(activityFilter(from, to, category, type, productType, participantId, lotCode, q));
    }

    // ------------------------------------------------------------------ lotes

    @GetMapping("/lots")
    public PageResponse<LotRow> lots(@RequestParam(required = false) String q,
            @RequestParam(required = false) String productType, @RequestParam(required = false) String stage,
            @RequestParam(required = false) Boolean original,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String sort, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return lots.search(new LotFilter(q, productType, stage, original, from, to, sort), page, size);
    }

    @GetMapping("/lots/by-code/{code}")
    public LotRow lotByCode(@PathVariable String code) {
        return lots.byCode(code);
    }

    @GetMapping("/lots/{id}/traceability")
    public LotTraceability traceability(@PathVariable UUID id) {
        return lots.traceability(id);
    }

    @GetMapping("/map")
    public List<MapPoint> map(@RequestParam(required = false) String kind,
            @RequestParam(required = false) String productType, @RequestParam(defaultValue = "500") int limit) {
        return lots.mapPoints(kind, productType, limit);
    }

    // ------------------------------------------------------------------ exportacion CSV

    private void csvHeaders(HttpServletResponse res, String name) {
        res.setContentType("text/csv; charset=UTF-8");
        res.setHeader("Content-Disposition", "attachment; filename=\"agroruta-" + name + "-"
                + LocalDate.now(clock.withZone(OversightSql.LIMA)) + ".csv\"");
        res.setHeader("Cache-Control", "no-store");
    }

    private static String describe(Object... pairs) {
        StringBuilder sb = new StringBuilder("filters: ");
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            Object v = pairs[i + 1];
            if (v != null && !(v instanceof String s && s.isBlank())) {
                sb.append(pairs[i]).append('=').append(v).append("; ");
            }
        }
        return sb.toString();
    }

    @GetMapping(value = "/export/listings", produces = "text/csv")
    public void exportListings(@RequestParam(required = false) String listingType,
            @RequestParam(required = false) String productType, @RequestParam(required = false) String status,
            @RequestParam(required = false) String age,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q, @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) String sort, HttpServletResponse res) throws IOException {
        ListingFilter f = listingFilter(listingType, productType, status, age, from, to, q, participantId, sort);
        listings.search(f, 0, 1); // valida los filtros antes de abrir la descarga
        csvHeaders(res, "publicaciones");
        export.listings(f, res.getOutputStream(), describe("listingType", listingType, "productType", productType,
                "status", status, "age", age, "from", from, "to", to, "q", q, "participantId", participantId));
    }

    @GetMapping(value = "/export/participants", produces = "text/csv")
    public void exportParticipants(@RequestParam(required = false) String role,
            @RequestParam(required = false) String status, @RequestParam(required = false) String q,
            @RequestParam(required = false) String sort, HttpServletResponse res) throws IOException {
        ParticipantFilter f = new ParticipantFilter(role, status, q, sort);
        directory.search(f, 0, 1);
        csvHeaders(res, "participantes");
        export.participants(f, res.getOutputStream(), describe("role", role, "status", status, "q", q));
    }

    @GetMapping(value = "/export/activity", produces = "text/csv")
    public void exportActivity(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String category, @RequestParam(required = false) String type,
            @RequestParam(required = false) String productType, @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) String lotCode, @RequestParam(required = false) String q,
            HttpServletResponse res) throws IOException {
        ActivityFilter f = activityFilter(from, to, category, type, productType, participantId, lotCode, q);
        activity.search(f, 0, 1);
        csvHeaders(res, "historial");
        export.activity(f, res.getOutputStream(), describe("from", from, "to", to, "category", category, "type", type,
                "productType", productType, "participantId", participantId, "lotCode", lotCode, "q", q));
    }

    @GetMapping(value = "/export/lots", produces = "text/csv")
    public void exportLots(@RequestParam(required = false) String q, @RequestParam(required = false) String productType,
            @RequestParam(required = false) String stage, @RequestParam(required = false) Boolean original,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String sort, HttpServletResponse res) throws IOException {
        LotFilter f = new LotFilter(q, productType, stage, original, from, to, sort);
        lots.search(f, 0, 1);
        csvHeaders(res, "lotes");
        export.lots(f, res.getOutputStream(), describe("q", q, "productType", productType, "stage", stage,
                "original", original, "from", from, "to", to));
    }

    @GetMapping(value = "/export/lots/{id}/traceability", produces = "text/csv")
    public void exportTraceability(@PathVariable UUID id, HttpServletResponse res) throws IOException {
        LotTraceability t = lots.traceability(id); // 404 antes de abrir la descarga si no existe
        csvHeaders(res, "trazabilidad-" + t.lot().code());
        export.traceability(t, res.getOutputStream());
    }
}
