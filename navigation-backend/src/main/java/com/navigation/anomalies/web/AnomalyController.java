package com.navigation.anomalies.web;

import com.navigation.anomalies.domain.AnomalyReviewStatus;
import com.navigation.anomalies.service.AnomalyService;
import com.navigation.anomalies.web.AnomalyDtos.AnomalyPage;
import com.navigation.anomalies.web.AnomalyDtos.AnomalyResponse;
import com.navigation.anomalies.web.AnomalyDtos.DismissRequest;
import com.navigation.anomalies.web.AnomalyDtos.ReviewRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Anomaly review — NON-CRITICAL detection candidates awaiting human judgement (SPEC §3.10 Phase 3,
 * governed by §6.2).
 *
 * <p><b>Governance.</b> Detection only surfaces candidates; a human confirms or dismisses each one
 * (§6.2 rule 1 + rule 5). Every list response carries a mandatory advisory banner, every candidate
 * states WHY it fired, and confirm/dismiss are recorded with reviewer + timestamp + comment and
 * auto-audited by the interceptor.
 *
 * <p><b>RBAC (SPEC §8).</b> This is quality/supervision territory. Reads are broad —
 * {@code ANOMALIES:READ} is granted to every operational + read-only role (same breadth as the
 * Statistics and Alerts rows). The review actions (confirm / dismiss / refresh) require
 * {@code ANOMALIES:REVIEW}, held only by the validation-capable roles SUPERVISEUR and QUALITE
 * (and ADMIN via the global wildcard) — the roles SPEC §8 charges with validation/compliance.
 */
@Tag(name = "Anomalies")
@RestController
@RequestMapping("/api/v1/anomalies")
@RequiredArgsConstructor
public class AnomalyController {

  private final AnomalyService anomalyService;

  @Operation(summary = "List anomaly candidates (optionally filter by review status)")
  @GetMapping
  @PreAuthorize("hasPermission('ANOMALIES','READ')")
  public AnomalyPage list(
      @RequestParam(required = false) AnomalyReviewStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return anomalyService.list(status, page, Math.min(size, 200));
  }

  @Operation(summary = "Count of NEW (unreviewed) anomaly candidates")
  @GetMapping("/count")
  @PreAuthorize("hasPermission('ANOMALIES','READ')")
  public Map<String, Long> count() {
    return Map.of("new", anomalyService.newCount());
  }

  @Operation(summary = "Confirm a candidate as a genuine anomaly (human review; comment optional)")
  @PutMapping("/{id}/confirm")
  @PreAuthorize("hasPermission('ANOMALIES','REVIEW')")
  public AnomalyResponse confirm(
      @PathVariable UUID id, @Valid @RequestBody(required = false) ReviewRequest req,
      Principal principal) {
    return anomalyService.confirm(id, principal.getName(), req == null ? null : req.comment());
  }

  @Operation(summary = "Dismiss a candidate as a false positive (human review; comment required)")
  @PutMapping("/{id}/dismiss")
  @PreAuthorize("hasPermission('ANOMALIES','REVIEW')")
  public AnomalyResponse dismiss(
      @PathVariable UUID id, @Valid @RequestBody DismissRequest req, Principal principal) {
    return anomalyService.dismiss(id, principal.getName(), req.comment());
  }

  @Operation(summary = "Re-scan operational data and flag new candidates (does not resolve any)")
  @PostMapping("/refresh")
  @PreAuthorize("hasPermission('ANOMALIES','REVIEW')")
  public Map<String, Integer> refresh() {
    return Map.of("created", anomalyService.refresh());
  }
}
