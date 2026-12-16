package com.navigation.integrations.web;

import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.web.FlightDtos.FlightResponse;
import com.navigation.integrations.service.FlightExportService;
import com.navigation.integrations.service.FlightImportParser;
import com.navigation.integrations.service.FlightImportService;
import com.navigation.integrations.tabular.TabularFormat;
import com.navigation.integrations.web.IntegrationDtos.FlightImportRequest;
import com.navigation.integrations.web.IntegrationDtos.ImportReport;
import com.navigation.integrations.web.IntegrationDtos.LdapStatusResponse;
import com.navigation.security.ldap.LdapProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * External integrations (Phase 3E): REST import/export of flights (CSV and Excel) for third-party
 * systems, plus a read-only LDAP/AD status summary.
 *
 * <p><b>RBAC (SPEC §8, Flights row = RCUE).</b> Import writes flights → gated on
 * {@code FLIGHTS:CREATE}. Export is a data-egress action → gated on {@code FLIGHTS:EXPORT}
 * (ADMIN/SUPERVISEUR/QUALITE). The LDAP config summary is administration territory →
 * {@code ADMIN:READ} (Admin row = A for ADMIN only). Every mutation/egress is audited.
 */
@Tag(name = "Integrations")
@RestController
@RequestMapping("/api/v1/integrations")
@RequiredArgsConstructor
public class IntegrationController {

  /** Literal (not {@code TabularFormat.XLSX.mediaType()}) because it is used in annotation attributes. */
  private static final String XLSX_MEDIA_TYPE =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

  private final FlightImportService importService;
  private final FlightExportService exportService;
  private final FlightImportParser importParser;
  private final LdapProperties ldapProperties;

  // --- Import --------------------------------------------------------------

  @Operation(summary = "Bulk-import flights from JSON (upsert by flight number + date; idempotent)")
  @PostMapping(value = "/flights/import", consumes = MediaType.APPLICATION_JSON_VALUE)
  @PreAuthorize("hasPermission('FLIGHTS','CREATE')")
  public ImportReport importJson(@Valid @RequestBody FlightImportRequest request) {
    return importService.importFlights(request.rows());
  }

  @Operation(summary = "Bulk-import flights from CSV (header-driven; upsert by flight number + date)")
  @PostMapping(value = "/flights/import/csv", consumes = "text/csv")
  @PreAuthorize("hasPermission('FLIGHTS','CREATE')")
  public ImportReport importCsv(@RequestBody byte[] csv) {
    return importService.importFlights(importParser.parse(TabularFormat.CSV, csv));
  }

  @Operation(summary = "Bulk-import flights from an Excel .xlsx workbook (first sheet; upsert by "
      + "flight number + date)")
  @PostMapping(value = "/flights/import/xlsx", consumes = XLSX_MEDIA_TYPE)
  @PreAuthorize("hasPermission('FLIGHTS','CREATE')")
  public ImportReport importXlsx(@RequestBody byte[] xlsx) {
    return importService.importFlights(importParser.parse(TabularFormat.XLSX, xlsx));
  }

  // --- Export --------------------------------------------------------------

  @Operation(summary = "Export matching flights as JSON (gated on FLIGHTS:EXPORT)")
  @GetMapping(value = "/flights/export.json", produces = MediaType.APPLICATION_JSON_VALUE)
  @PreAuthorize("hasPermission('FLIGHTS','EXPORT')")
  public List<FlightResponse> exportJson(
      @RequestParam(required = false) String flightNumber,
      @RequestParam(required = false) FlightStatus status,
      @RequestParam(required = false) String airlineCode,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    return exportService.exportJson(flightNumber, status, airlineCode, from, to);
  }

  @Operation(summary = "Export matching flights as CSV (gated on FLIGHTS:EXPORT)")
  @GetMapping(value = "/flights/export.csv", produces = "text/csv")
  @PreAuthorize("hasPermission('FLIGHTS','EXPORT')")
  public ResponseEntity<String> exportCsv(
      @RequestParam(required = false) String flightNumber,
      @RequestParam(required = false) FlightStatus status,
      @RequestParam(required = false) String airlineCode,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    String csv = exportService.exportCsv(flightNumber, status, airlineCode, from, to);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"flights-export.csv\"")
        .body(csv);
  }

  @Operation(summary = "Export matching flights as Excel .xlsx (gated on FLIGHTS:EXPORT)")
  @GetMapping(value = "/flights/export.xlsx", produces = XLSX_MEDIA_TYPE)
  @PreAuthorize("hasPermission('FLIGHTS','EXPORT')")
  public ResponseEntity<byte[]> exportXlsx(
      @RequestParam(required = false) String flightNumber,
      @RequestParam(required = false) FlightStatus status,
      @RequestParam(required = false) String airlineCode,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    byte[] xlsx = exportService.exportExcel(flightNumber, status, airlineCode, from, to);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(XLSX_MEDIA_TYPE))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"flights-export.xlsx\"")
        .body(xlsx);
  }

  // --- LDAP status ---------------------------------------------------------

  @Operation(summary = "Read-only LDAP/AD configuration summary (no secrets)")
  @GetMapping(value = "/ldap", produces = MediaType.APPLICATION_JSON_VALUE)
  @PreAuthorize("hasPermission('ADMIN','READ')")
  public LdapStatusResponse ldapStatus() {
    return new LdapStatusResponse(
        ldapProperties.isEnabled(),
        ldapProperties.getUrl(),
        ldapProperties.getBaseDn(),
        ldapProperties.getUserSearchBase(),
        ldapProperties.getGroupSearchBase(),
        ldapProperties.getDefaultRole(),
        ldapProperties.getGroupRoleMappings());
  }
}
