package com.eventsphere.controller;

import com.eventsphere.dto.report.AdminReportResponse;
import com.eventsphere.dto.report.EventReportResponse;
import com.eventsphere.dto.report.OrganizerReportResponse;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.ReportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/organizer")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    public OrganizerReportResponse organizer(@RequestParam(required = false) UUID organizerId,
                                             @AuthenticationPrincipal AppUserPrincipal actor) {
        return reportService.organizerReport(actor, organizerId);
    }

    @GetMapping("/event/{eventId}")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    public EventReportResponse event(@PathVariable UUID eventId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return reportService.eventReport(eventId, actor);
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminReportResponse admin() {
        return reportService.adminReport();
    }
}
