package com.navigation.integrations.service;

import com.navigation.audit.service.AuditService;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.service.FlightService;
import com.navigation.flights.web.FlightDtos.FlightResponse;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Flight export for third-party consumption (Phase 3E, SPEC §3.3 / §8 Flights EXPORT). Reuses the
 * existing {@link FlightService} exporter (CSV) and row projection (JSON) rather than duplicating a
 * second exporter. Each export is a data-egress action and is explicitly audited (a GET is not
 * covered by the mutation audit interceptor).
 */
@Service
@RequiredArgsConstructor
public class FlightExportService {

  private final FlightService flightService;
  private final AuditService auditService;

  public List<FlightResponse> exportJson(String flightNumber, FlightStatus status,
      String airlineCode, Instant from, Instant to) {
    List<FlightResponse> rows = flightService.exportRows(flightNumber, status, airlineCode, from, to);
    audit("json", rows.size());
    return rows;
  }

  public String exportCsv(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to) {
    String csv = flightService.exportCsv(flightNumber, status, airlineCode, from, to);
    audit("csv", -1);
    return csv;
  }

  public byte[] exportExcel(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to) {
    byte[] xlsx = flightService.exportExcel(flightNumber, status, airlineCode, from, to);
    audit("xlsx", -1);
    return xlsx;
  }

  private void audit(String format, int rowCount) {
    auditService.record(actor(), "EXPORT_FLIGHTS_" + format.toUpperCase(), "GET",
        "/api/v1/integrations/flights/export." + format, 200, null);
  }

  private static String actor() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "system" : auth.getName();
  }
}
