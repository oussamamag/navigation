package com.navigation.statistics.web;

import com.navigation.statistics.service.StatisticsService;
import com.navigation.statistics.web.StatisticsDtos.Overview;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Statistics & reporting (SPEC §8.4). */
@Tag(name = "Statistics")
@RestController
@RequestMapping("/api/v1/statistics")
@RequiredArgsConstructor
public class StatisticsController {

  private final StatisticsService statisticsService;

  @Operation(summary = "Traffic overview (KPIs + breakdowns) over an optional window")
  @GetMapping("/overview")
  @PreAuthorize("hasPermission('STATISTICS','READ')")
  public Overview overview(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    return statisticsService.overview(from, to);
  }

  @Operation(summary = "Export the statistics summary as CSV")
  @GetMapping(value = "/export.csv", produces = "text/csv")
  @PreAuthorize("hasPermission('STATISTICS','EXPORT')")
  public ResponseEntity<String> exportCsv(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"statistics.csv\"")
        .body(statisticsService.exportCsv(from, to));
  }

  @Operation(summary = "Export the statistics summary as PDF")
  @GetMapping(value = "/export.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
  @PreAuthorize("hasPermission('STATISTICS','EXPORT')")
  public ResponseEntity<byte[]> exportPdf(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"statistics.pdf\"")
        .body(statisticsService.exportPdf(from, to));
  }

  @Operation(summary = "Export the statistics summary as Excel")
  @GetMapping(value = "/export.xlsx",
      produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
  @PreAuthorize("hasPermission('STATISTICS','EXPORT')")
  public ResponseEntity<byte[]> exportExcel(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"statistics.xlsx\"")
        .body(statisticsService.exportExcel(from, to));
  }
}
