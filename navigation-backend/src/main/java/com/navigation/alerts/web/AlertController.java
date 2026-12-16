package com.navigation.alerts.web;

import com.navigation.alerts.domain.AlertStatus;
import com.navigation.alerts.service.AlertService;
import com.navigation.alerts.web.AlertDtos.AlertPage;
import com.navigation.alerts.web.AlertDtos.AlertResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Alert center (SPEC §19.1). Aggregated operational alerts, guarded by ALERTS:* permissions. */
@Tag(name = "Alerts")
@RestController
@RequestMapping("/api/v1/alerts")
@RequiredArgsConstructor
public class AlertController {

  private final AlertService alertService;

  @Operation(summary = "List alerts (optionally filter by status)")
  @GetMapping
  @PreAuthorize("hasPermission('ALERTS','READ')")
  public AlertPage list(
      @RequestParam(required = false) AlertStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return alertService.list(status, page, Math.min(size, 200));
  }

  @Operation(summary = "Count of open alerts (for the notifications badge)")
  @GetMapping("/count")
  @PreAuthorize("hasPermission('ALERTS','READ')")
  public Map<String, Long> count() {
    return Map.of("open", alertService.openCount());
  }

  @Operation(summary = "Acknowledge an alert")
  @PutMapping("/{id}/acknowledge")
  @PreAuthorize("hasPermission('ALERTS','MANAGE')")
  public AlertResponse acknowledge(@PathVariable UUID id, Principal principal) {
    return alertService.acknowledge(id, principal.getName());
  }

  @Operation(summary = "Re-scan sources and generate new alerts")
  @PostMapping("/refresh")
  @PreAuthorize("hasPermission('ALERTS','MANAGE')")
  public Map<String, Integer> refresh() {
    return Map.of("created", alertService.refresh());
  }
}
