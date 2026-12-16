package com.navigation.dashboard.web;

import com.navigation.dashboard.service.DashboardService;
import com.navigation.dashboard.web.DashboardDtos.DashboardSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consolidated command dashboard (SPEC §3.10, §7 page-1 mockup; Phase 4.2). Read-only composition
 * of existing modules — no mutations, hence no audit rows. The endpoint is gated by
 * {@code STATISTICS:READ}; each cross-module KPI inside the payload is additionally gated
 * server-side against the caller's own permissions (see {@link DashboardService}).
 */
@Tag(name = "Dashboard")
@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

  private final DashboardService dashboardService;

  @Operation(
      summary = "Consolidated dashboard summary",
      description =
          "Global traffic KPIs + cross-module counts (documents, alerts, anomalies, agents, "
              + "expiring certifications), each hidden (null) unless the caller holds the matching "
              + "permission. An optional siteId scopes the workforce KPIs to one site "
              + "(requires SITES:READ); traffic is always global.")
  @GetMapping("/summary")
  @PreAuthorize("hasPermission('STATISTICS','READ')")
  public DashboardSummary summary(
      @RequestParam(required = false) UUID siteId,
      @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      Authentication authentication) {
    return dashboardService.summary(siteId, from, to, authentication);
  }
}
