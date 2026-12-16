package com.navigation.apron.web;

import com.navigation.apron.domain.ApronLogCategory;
import com.navigation.apron.service.ApronService;
import com.navigation.apron.web.ApronDtos.ApronLogPage;
import com.navigation.apron.web.ApronDtos.ApronLogRequest;
import com.navigation.apron.web.ApronDtos.ApronLogResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Bureau de piste — apron log + daily report (SPEC §8.2). Guarded by APRON:* permissions. */
@Tag(name = "Bureau de Piste")
@RestController
@RequestMapping("/api/v1/apron")
@RequiredArgsConstructor
public class ApronController {

  private final ApronService apronService;

  @Operation(summary = "List apron log entries (filter by day and/or category)")
  @GetMapping("/log")
  @PreAuthorize("hasPermission('APRON','READ')")
  public ApronLogPage list(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam(required = false) ApronLogCategory category,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return apronService.list(date, category, page, Math.min(size, 200));
  }

  @Operation(summary = "Record an apron log entry")
  @PostMapping("/log")
  @PreAuthorize("hasPermission('APRON','CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public ApronLogResponse create(@Valid @RequestBody ApronLogRequest request) {
    return apronService.create(request);
  }

  @Operation(summary = "Delete an apron log entry")
  @DeleteMapping("/log/{id}")
  @PreAuthorize("hasPermission('APRON','DELETE')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id) {
    apronService.delete(id);
  }

  @Operation(summary = "Daily apron report (movements + log) as CSV")
  @GetMapping(value = "/report.csv", produces = "text/csv")
  @PreAuthorize("hasPermission('APRON','READ')")
  public ResponseEntity<String> report(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"rapport-piste.csv\"")
        .body(apronService.dailyReportCsv(date));
  }

  @Operation(summary = "Daily apron report (movements + log) as PDF")
  @GetMapping(value = "/report.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
  @PreAuthorize("hasPermission('APRON','READ')")
  public ResponseEntity<byte[]> reportPdf(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"rapport-piste.pdf\"")
        .body(apronService.dailyReportPdf(date));
  }

  @Operation(summary = "Daily apron report (movements + log) as Excel")
  @GetMapping(value = "/report.xlsx",
      produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
  @PreAuthorize("hasPermission('APRON','READ')")
  public ResponseEntity<byte[]> reportExcel(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"rapport-piste.xlsx\"")
        .body(apronService.dailyReportExcel(date));
  }
}
