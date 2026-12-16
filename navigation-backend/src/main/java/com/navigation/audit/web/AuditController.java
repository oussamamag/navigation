package com.navigation.audit.web;

import com.navigation.audit.service.AuditService;
import com.navigation.audit.web.AuditDtos.AuditPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Audit trail viewer (SPEC §9.4). Guarded by AUDIT:READ (SUPERVISEUR, QUALITE, ADMIN). */
@Tag(name = "Audit")
@RestController
@RequestMapping("/api/v1/audit")
@RequiredArgsConstructor
public class AuditController {

  private final AuditService auditService;

  @Operation(summary = "Search the audit trail (filter by actor, action, date range)")
  @GetMapping
  @PreAuthorize("hasPermission('AUDIT','READ')")
  public AuditPage search(
      @RequestParam(required = false) String actor,
      @RequestParam(required = false) String action,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size) {
    return auditService.search(actor, action, from, to, page, Math.min(size, 100));
  }
}
