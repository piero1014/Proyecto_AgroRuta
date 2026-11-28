package site.clikplus.App_AgroRuta.reporting.web;

import java.time.OffsetDateTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import site.clikplus.App_AgroRuta.reporting.service.ReportService;
import site.clikplus.App_AgroRuta.reporting.web.dto.ReportSummary;

/** Reportes agregados de solo lectura. Roles REGULATOR y ADMIN (SecurityConfig). */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/summary")
    public ReportSummary summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        return service.summary(from == null ? null : from.toInstant(), to == null ? null : to.toInstant());
    }
}
