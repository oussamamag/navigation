package com.navigation.flights.web;

import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.service.FlightService;
import com.navigation.flights.web.FlightDtos.FlightDetailResponse;
import com.navigation.flights.web.FlightDtos.FlightEventRequest;
import com.navigation.flights.web.FlightDtos.FlightEventResponse;
import com.navigation.flights.web.FlightDtos.FlightPage;
import com.navigation.flights.web.FlightDtos.FlightRequest;
import com.navigation.flights.web.FlightDtos.StatusChangeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Flights / exploitation (SPEC §8.1). Guarded by the FLIGHTS:* permissions. */
@Tag(name = "Flights")
@RestController
@RequestMapping("/api/v1/flights")
@RequiredArgsConstructor
public class FlightController {

  private final FlightService flightService;

  @Operation(summary = "Search flights (multi-criteria, paged)")
  @GetMapping
  @PreAuthorize("hasPermission('FLIGHTS','READ')")
  public FlightPage search(
      @RequestParam(required = false) String flightNumber,
      @RequestParam(required = false) FlightStatus status,
      @RequestParam(required = false) String airlineCode,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size) {
    return flightService.search(flightNumber, status, airlineCode, from, to, page, Math.min(size, 200));
  }

  @Operation(summary = "Get a flight with its events")
  @GetMapping("/{id}")
  @PreAuthorize("hasPermission('FLIGHTS','READ')")
  public FlightDetailResponse get(@PathVariable UUID id) {
    return flightService.get(id);
  }

  @Operation(summary = "Create a flight")
  @PostMapping
  @PreAuthorize("hasPermission('FLIGHTS','CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public FlightDetailResponse create(@Valid @RequestBody FlightRequest request) {
    return flightService.create(request);
  }

  @Operation(summary = "Update a flight")
  @PutMapping("/{id}")
  @PreAuthorize("hasPermission('FLIGHTS','UPDATE')")
  public FlightDetailResponse update(@PathVariable UUID id, @Valid @RequestBody FlightRequest request) {
    return flightService.update(id, request);
  }

  @Operation(summary = "Change a flight's status (logs an event)")
  @PutMapping("/{id}/status")
  @PreAuthorize("hasPermission('FLIGHTS','UPDATE')")
  public FlightDetailResponse changeStatus(
      @PathVariable UUID id, @Valid @RequestBody StatusChangeRequest request) {
    return flightService.changeStatus(id, request.status(), request.note());
  }

  @Operation(summary = "Log an operational event on a flight")
  @PostMapping("/{id}/events")
  @PreAuthorize("hasPermission('FLIGHTS','UPDATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public FlightEventResponse addEvent(
      @PathVariable UUID id, @Valid @RequestBody FlightEventRequest request) {
    return flightService.addEvent(id, request);
  }

  @Operation(summary = "Delete a flight")
  @DeleteMapping("/{id}")
  @PreAuthorize("hasPermission('FLIGHTS','DELETE')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id) {
    flightService.delete(id);
  }

  @Operation(summary = "Export matching flights as CSV")
  @GetMapping(value = "/export.csv", produces = "text/csv")
  @PreAuthorize("hasPermission('FLIGHTS','EXPORT')")
  public ResponseEntity<String> exportCsv(
      @RequestParam(required = false) String flightNumber,
      @RequestParam(required = false) FlightStatus status,
      @RequestParam(required = false) String airlineCode,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    String csv = flightService.exportCsv(flightNumber, status, airlineCode, from, to);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"flights.csv\"")
        .body(csv);
  }

  @Operation(summary = "Export matching flights as PDF")
  @GetMapping(value = "/export.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
  @PreAuthorize("hasPermission('FLIGHTS','EXPORT')")
  public ResponseEntity<byte[]> exportPdf(
      @RequestParam(required = false) String flightNumber,
      @RequestParam(required = false) FlightStatus status,
      @RequestParam(required = false) String airlineCode,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    byte[] pdf = flightService.exportPdf(flightNumber, status, airlineCode, from, to);
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"flights.pdf\"")
        .body(pdf);
  }

  @Operation(summary = "Export matching flights as Excel")
  @GetMapping(value = "/export.xlsx",
      produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
  @PreAuthorize("hasPermission('FLIGHTS','EXPORT')")
  public ResponseEntity<byte[]> exportExcel(
      @RequestParam(required = false) String flightNumber,
      @RequestParam(required = false) FlightStatus status,
      @RequestParam(required = false) String airlineCode,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    byte[] xlsx = flightService.exportExcel(flightNumber, status, airlineCode, from, to);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"flights.xlsx\"")
        .body(xlsx);
  }
}
