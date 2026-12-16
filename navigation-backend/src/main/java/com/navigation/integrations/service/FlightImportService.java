package com.navigation.integrations.service;

import com.navigation.audit.service.AuditService;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.FlightRepository;
import com.navigation.flights.service.FlightService;
import com.navigation.flights.web.FlightDtos.FlightRequest;
import com.navigation.integrations.web.IntegrationDtos.FlightImportRow;
import com.navigation.integrations.web.IntegrationDtos.ImportReport;
import com.navigation.integrations.web.IntegrationDtos.ImportRowResult;
import com.navigation.integrations.web.IntegrationDtos.RowOutcome;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Bulk import of flights from third-party systems (Phase 3E, SPEC §3.3). Each row is validated and
 * upserted by natural key ({@code flightNumber} + the UTC day of {@code scheduledDeparture}), so
 * re-importing the same feed <b>updates</b> rather than duplicates — the path is idempotent-friendly.
 *
 * <p>Reference resolution and entity mapping are delegated to {@link FlightService} (no duplicate
 * exporter/mapper). Rows are processed independently: a bad row is captured in the report as
 * {@code FAILED} with a reason and never rolls back the successful ones (each create/update runs in
 * its own transaction). The whole import is audited as a data-ingestion action.
 */
@Service
@RequiredArgsConstructor
public class FlightImportService {

  private final FlightService flightService;
  private final FlightRepository flights;
  private final AuditService auditService;

  public ImportReport importFlights(List<FlightImportRow> rows) {
    List<ImportRowResult> results = new ArrayList<>(rows.size());
    int imported = 0;
    int updated = 0;
    int failed = 0;

    for (int i = 0; i < rows.size(); i++) {
      FlightImportRow row = rows.get(i);
      try {
        String error = validate(row);
        if (error != null) {
          results.add(new ImportRowResult(i, row.flightNumber(), RowOutcome.FAILED, error));
          failed++;
          continue;
        }
        Optional<Flight> existing = findByNaturalKey(row);
        FlightRequest request = toRequest(row);
        if (existing.isPresent()) {
          flightService.update(existing.get().getId(), request);
          results.add(new ImportRowResult(i, row.flightNumber(), RowOutcome.UPDATED,
              "Matched " + existing.get().getId()));
          updated++;
        } else {
          flightService.create(request);
          results.add(new ImportRowResult(i, row.flightNumber(), RowOutcome.IMPORTED, "Created"));
          imported++;
        }
      } catch (RuntimeException e) {
        // Unknown reference (airline/airport/aircraft) or any other row-level failure.
        results.add(new ImportRowResult(i, row.flightNumber(), RowOutcome.FAILED,
            e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        failed++;
      }
    }

    ImportReport report = new ImportReport(rows.size(), imported, updated, 0, failed, results);
    auditService.record(actor(), "IMPORT_FLIGHTS", "POST", "/api/v1/integrations/flights/import",
        200, null);
    return report;
  }

  /** Validate a row's required/semantic constraints. Returns a reason, or null when valid. */
  private static String validate(FlightImportRow row) {
    if (!StringUtils.hasText(row.flightNumber())) {
      return "flightNumber is required";
    }
    if (row.flightNumber().length() > 16) {
      return "flightNumber exceeds 16 characters";
    }
    if (!StringUtils.hasText(row.airlineCode())) {
      return "airlineCode is required";
    }
    if (!StringUtils.hasText(row.aircraftTypeCode())) {
      return "aircraftTypeCode is required";
    }
    if (!StringUtils.hasText(row.originCode())) {
      return "originCode is required";
    }
    if (!StringUtils.hasText(row.destinationCode())) {
      return "destinationCode is required";
    }
    if (row.scheduledDeparture() == null) {
      return "scheduledDeparture is required (natural key)";
    }
    return null;
  }

  private Optional<Flight> findByNaturalKey(FlightImportRow row) {
    Instant start = row.scheduledDeparture().atZone(ZoneOffset.UTC).toLocalDate()
        .atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant endExclusive = start.plus(1, ChronoUnit.DAYS);
    return flights
        .findFirstByFlightNumberAndScheduledDepartureGreaterThanEqualAndScheduledDepartureLessThan(
            row.flightNumber(), start, endExclusive);
  }

  private static FlightRequest toRequest(FlightImportRow row) {
    FlightStatus status = row.status() == null ? FlightStatus.SCHEDULED : row.status();
    return new FlightRequest(
        row.flightNumber(),
        row.airlineCode(),
        row.aircraftTypeCode(),
        row.originCode(),
        row.destinationCode(),
        row.scheduledDeparture(),
        row.scheduledArrival(),
        row.actualDeparture(),
        row.actualArrival(),
        row.runway(),
        status,
        row.remarks());
  }

  private static String actor() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "system" : auth.getName();
  }
}
