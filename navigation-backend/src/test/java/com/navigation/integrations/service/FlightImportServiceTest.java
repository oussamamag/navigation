package com.navigation.integrations.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.audit.service.AuditService;
import com.navigation.common.exception.NotFoundException;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.FlightRepository;
import com.navigation.flights.service.FlightService;
import com.navigation.flights.web.FlightDtos.FlightRequest;
import com.navigation.integrations.web.IntegrationDtos.FlightImportRow;
import com.navigation.integrations.web.IntegrationDtos.ImportReport;
import com.navigation.integrations.web.IntegrationDtos.RowOutcome;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Flight import (Phase 3E). Covers the happy path (create), idempotent upsert by natural key
 * (flight number + scheduled-departure day → update, not duplicate), validation failures reported
 * per-row without aborting the batch, and unknown-reference failures. Every import is audited.
 */
@ExtendWith(MockitoExtension.class)
class FlightImportServiceTest {

  @Mock private FlightService flightService;
  @Mock private FlightRepository flights;
  @Mock private AuditService auditService;

  @InjectMocks private FlightImportService service;

  private static FlightImportRow row(String number, Instant sched) {
    return new FlightImportRow(number, "AF", "A320", "DAAG", "LFPG",
        sched, null, null, null, "27L", FlightStatus.SCHEDULED, "ok");
  }

  private void noExisting() {
    when(flights
        .findFirstByFlightNumberAndScheduledDepartureGreaterThanEqualAndScheduledDepartureLessThan(
            any(), any(), any()))
        .thenReturn(Optional.empty());
  }

  @Test
  void createsNewFlightWhenNoNaturalKeyMatch() {
    noExisting();
    ImportReport report = service.importFlights(
        List.of(row("AF123", Instant.parse("2026-07-14T08:00:00Z"))));

    assertThat(report.total()).isEqualTo(1);
    assertThat(report.imported()).isEqualTo(1);
    assertThat(report.updated()).isZero();
    assertThat(report.results().get(0).outcome()).isEqualTo(RowOutcome.IMPORTED);
    verify(flightService).create(any(FlightRequest.class));
    verify(auditService).record(any(), eq("IMPORT_FLIGHTS"), eq("POST"), any(), eq(200), any());
  }

  @Test
  void updatesExistingFlightByNaturalKeyIdempotently() {
    Flight existing = new Flight();
    existing.setId(UUID.randomUUID());
    when(flights
        .findFirstByFlightNumberAndScheduledDepartureGreaterThanEqualAndScheduledDepartureLessThan(
            eq("AF123"), any(), any()))
        .thenReturn(Optional.of(existing));

    ImportReport report = service.importFlights(
        List.of(row("AF123", Instant.parse("2026-07-14T08:00:00Z"))));

    assertThat(report.updated()).isEqualTo(1);
    assertThat(report.imported()).isZero();
    assertThat(report.results().get(0).outcome()).isEqualTo(RowOutcome.UPDATED);
    verify(flightService).update(eq(existing.getId()), any(FlightRequest.class));
    verify(flightService, never()).create(any());
  }

  @Test
  void reportsValidationFailureWithoutAbortingBatch() {
    noExisting();
    FlightImportRow bad = new FlightImportRow(" ", "AF", "A320", "DAAG", "LFPG",
        Instant.parse("2026-07-14T08:00:00Z"), null, null, null, null, null, null);
    FlightImportRow missingSched = new FlightImportRow("AF200", "AF", "A320", "DAAG", "LFPG",
        null, null, null, null, null, null, null);

    ImportReport report = service.importFlights(
        List.of(bad, row("AF123", Instant.parse("2026-07-14T08:00:00Z")), missingSched));

    assertThat(report.total()).isEqualTo(3);
    assertThat(report.failed()).isEqualTo(2);
    assertThat(report.imported()).isEqualTo(1);
    assertThat(report.results().get(0).outcome()).isEqualTo(RowOutcome.FAILED);
    assertThat(report.results().get(0).message()).contains("flightNumber");
    assertThat(report.results().get(2).message()).contains("scheduledDeparture");
    // The good middle row still went through.
    verify(flightService, times(1)).create(any(FlightRequest.class));
  }

  @Test
  void reportsUnknownReferenceAsFailedRow() {
    noExisting();
    when(flightService.create(any(FlightRequest.class)))
        .thenThrow(new NotFoundException("Unknown airline: ZZ"));

    ImportReport report = service.importFlights(
        List.of(row("AF123", Instant.parse("2026-07-14T08:00:00Z"))));

    assertThat(report.failed()).isEqualTo(1);
    assertThat(report.results().get(0).outcome()).isEqualTo(RowOutcome.FAILED);
    assertThat(report.results().get(0).message()).contains("Unknown airline");
  }
}
