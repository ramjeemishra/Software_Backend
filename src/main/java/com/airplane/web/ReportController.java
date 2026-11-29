package com.airplane.web;

import com.airplane.dto.Views.*;
import com.airplane.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasAnyRole('ADMIN','OPERATIONS')")
public class ReportController {
    private final ReportService reports;

    public ReportController(ReportService reports) { this.reports = reports; }

    @GetMapping("/dashboard")
    public Dashboard dashboard() { return reports.dashboard(); }

    @GetMapping("/bookings")
    public List<StatusCount> bookings() { return reports.bookingSummary(); }

    @GetMapping("/utilization")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UtilizationRow> utilization(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.utilization(from, to);
    }

    @GetMapping("/revenue")
    @PreAuthorize("hasRole('ADMIN')")
    public List<RevenueRow> revenue(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.revenue(from, to);
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasRole('ADMIN')")
    public List<TransactionRow> transactions(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.transactions(from, to);
    }

    @GetMapping("/maintenance")
    public List<MaintenanceView> maintenance() { return reports.maintenanceSchedule(); }

    @GetMapping(value = "/{type}.csv", produces = "text/csv")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> csv(@PathVariable String type,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + type + "-report.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(reports.csv(type, from, to));
    }
}
