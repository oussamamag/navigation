package com.navigation.statistics.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.navigation.flights.domain.AircraftType;
import com.navigation.flights.domain.Airline;
import com.navigation.flights.domain.Airport;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.FlightRepository;
import com.navigation.statistics.web.StatisticsDtos.Overview;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;

/**
 * SPEC §8.4 "analyse des retards": {@code avgDelayMinutes} must average only flights with a
 * positive, fully-recorded delay and fall back to 0.0 (never throw) when none exist. Also covers
 * the PDF/XLSX export renderers wired alongside the existing CSV export.
 */
@ExtendWith(MockitoExtension.class)
class StatisticsServiceTest {

  @Mock private FlightRepository flights;

  private StatisticsService service;

  private static Flight flight(FlightStatus status, Instant scheduledDeparture, Instant actualDeparture) {
    Airline airline = new Airline();
    airline.setCode("AH");
    airline.setName("Air Algérie");
    AircraftType type = new AircraftType();
    type.setCode("A320");
    type.setName("Airbus A320");
    Airport origin = new Airport();
    origin.setCode("DAAG");
    origin.setName("Alger");
    Airport destination = new Airport();
    destination.setCode("LFPG");
    destination.setName("Paris CDG");

    Flight f = new Flight();
    f.setFlightNumber("AH1000");
    f.setAirline(airline);
    f.setAircraftType(type);
    f.setOrigin(origin);
    f.setDestination(destination);
    f.setStatus(status);
    f.setScheduledDeparture(scheduledDeparture);
    f.setActualDeparture(actualDeparture);
    return f;
  }

  // --- happy path: mixed on-time/delayed flights ---------------------------

  @Test
  void avgDelayMinutesAveragesOnlyPositiveFullyRecordedDelays() {
    service = new StatisticsService(flights);
    Instant sched = Instant.parse("2026-01-01T08:00:00Z");
    List<Flight> data = List.of(
        flight(FlightStatus.DELAYED, sched, sched.plusSeconds(30 * 60)), // +30min
        flight(FlightStatus.DELAYED, sched, sched.plusSeconds(90 * 60)), // +90min
        flight(FlightStatus.LANDED, sched, sched), // on time, excluded (not positive)
        flight(FlightStatus.SCHEDULED, sched, null)); // actualDeparture missing, excluded
    when(flights.findAll(any(Specification.class))).thenReturn(data);

    Overview o = service.overview(null, null);

    assertThat(o.avgDelayMinutes()).isEqualTo(60.0); // (30 + 90) / 2
  }

  // --- validation-fail / edge case: nothing qualifies -> 0.0, never throws -

  @Test
  void avgDelayMinutesIsZeroWhenNoFlightHasAPositiveRecordedDelay() {
    service = new StatisticsService(flights);
    Instant sched = Instant.parse("2026-01-01T08:00:00Z");
    List<Flight> data = List.of(
        flight(FlightStatus.LANDED, sched, sched),
        flight(FlightStatus.SCHEDULED, sched, null));
    when(flights.findAll(any(Specification.class))).thenReturn(data);

    Overview o = service.overview(null, null);

    assertThat(o.avgDelayMinutes()).isEqualTo(0.0);
  }

  @Test
  void avgDelayMinutesIsZeroOnAnEmptyWindow() {
    service = new StatisticsService(flights);
    when(flights.findAll(any(Specification.class))).thenReturn(List.of());

    Overview o = service.overview(null, null);

    assertThat(o.avgDelayMinutes()).isEqualTo(0.0);
    assertThat(o.totalFlights()).isZero();
  }

  // --- PDF/Excel exports: same data as the CSV export, just rendered -------

  @Test
  void exportPdfProducesANonEmptyPdfDocument() {
    service = new StatisticsService(flights);
    when(flights.findAll(any(Specification.class))).thenReturn(
        List.of(flight(FlightStatus.DELAYED, Instant.parse("2026-01-01T08:00:00Z"),
            Instant.parse("2026-01-01T08:45:00Z"))));

    byte[] pdf = service.exportPdf(null, null);

    assertThat(pdf).isNotEmpty();
    assertThat(new String(pdf, 0, 5, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
  }

  @Test
  void exportExcelProducesANonEmptyXlsxWorkbook() {
    service = new StatisticsService(flights);
    when(flights.findAll(any(Specification.class))).thenReturn(
        List.of(flight(FlightStatus.DELAYED, Instant.parse("2026-01-01T08:00:00Z"),
            Instant.parse("2026-01-01T08:45:00Z"))));

    byte[] xlsx = service.exportExcel(null, null);

    // .xlsx is a zip container — "PK" magic bytes
    assertThat(xlsx).isNotEmpty();
    assertThat(xlsx[0]).isEqualTo((byte) 'P');
    assertThat(xlsx[1]).isEqualTo((byte) 'K');
  }
}
