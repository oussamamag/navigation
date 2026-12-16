package com.navigation.predictions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.FlightRepository;
import com.navigation.predictions.domain.PredictionRun;
import com.navigation.predictions.domain.PredictionType;
import com.navigation.predictions.repository.PredictionRunRepository;
import com.navigation.predictions.web.PredictionDtos.DelayRiskForecastRequest;
import com.navigation.predictions.web.PredictionDtos.DelayRiskForecastResponse;
import com.navigation.predictions.web.PredictionDtos.TrafficForecastRequest;
import com.navigation.predictions.web.PredictionDtos.TrafficForecastResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Unit tests for the advisory forecasting heuristics. The repository is mocked, so filtering is not
 * exercised here — these assert the heuristic maths, the governance contract (every response is
 * advisory + human-validation-required and states its method/window), and that each forecast
 * persists a traceability run (SPEC §6.2).
 */
@ExtendWith(MockitoExtension.class)
class PredictionServiceTest {

  @Mock private FlightRepository flights;
  @Mock private PredictionRunRepository runs;

  private PredictionService service;

  @BeforeEach
  void setUp() {
    service = new PredictionService(flights, runs, new ObjectMapper());
    ReflectionTestUtils.setField(service, "defaultHorizon", 7);
    ReflectionTestUtils.setField(service, "defaultLookback", 30);
    ReflectionTestUtils.setField(service, "moderateThreshold", 10.0);
    ReflectionTestUtils.setField(service, "highThreshold", 25.0);
    when(runs.save(any(PredictionRun.class))).thenAnswer(inv -> {
      PredictionRun r = inv.getArgument(0);
      r.setId(UUID.randomUUID());
      return r;
    });
  }

  private static Flight flight(Instant scheduledDeparture, FlightStatus status) {
    Flight f = new Flight();
    f.setScheduledDeparture(scheduledDeparture);
    f.setStatus(status);
    return f;
  }

  private static Instant daysAgoAt(int days, int hour) {
    return LocalDate.now(ZoneOffset.UTC).minusDays(days)
        .atTime(hour, 0).toInstant(ZoneOffset.UTC);
  }

  // --- happy path: traffic --------------------------------------------------

  @Test
  void trafficForecastIsAdvisoryTraceableAndSized() {
    List<Flight> data = new ArrayList<>();
    for (int d = 1; d <= 21; d++) {
      data.add(flight(daysAgoAt(d, 10), FlightStatus.LANDED));
      data.add(flight(daysAgoAt(d, 14), FlightStatus.LANDED));
    }
    when(flights.findAll(any(Specification.class))).thenReturn(data);

    TrafficForecastResponse res =
        service.forecastTraffic(new TrafficForecastRequest(5, 28, null, null), "planner");

    // Governance: advisory + human validation, method & window disclosed, run persisted.
    assertThat(res.advisory().advisory()).isTrue();
    assertThat(res.advisory().humanValidationRequired()).isTrue();
    assertThat(res.advisory().notice()).contains("Validation humaine requise");
    assertThat(res.method()).contains("jour de semaine").contains("28");
    assertThat(res.lookbackDays()).isEqualTo(28);
    assertThat(res.type()).isEqualTo(PredictionType.TRAFFIC);
    assertThat(res.runId()).isNotNull();
    assertThat(res.daily()).hasSize(5);
    assertThat(res.historicalFlights()).isEqualTo(42);
    assertThat(res.daily()).allSatisfy(p -> assertThat(p.value()).isGreaterThanOrEqualTo(0.0));

    ArgumentCaptor<PredictionRun> captor = ArgumentCaptor.forClass(PredictionRun.class);
    verify(runs).save(captor.capture());
    assertThat(captor.getValue().getType()).isEqualTo(PredictionType.TRAFFIC);
    assertThat(captor.getValue().getActor()).isEqualTo("planner");
    assertThat(captor.getValue().getSummary()).contains("historicalFlights");
  }

  // --- happy path: delay risk ----------------------------------------------

  @Test
  void delayRiskForecastComputesRatesAndBandsRisk() {
    List<Flight> data = new ArrayList<>();
    // 10 flights all at 09:00 two days ago: 2 delayed, 1 cancelled, 7 landed.
    for (int i = 0; i < 7; i++) {
      data.add(flight(daysAgoAt(2, 9), FlightStatus.LANDED));
    }
    data.add(flight(daysAgoAt(2, 9), FlightStatus.DELAYED));
    data.add(flight(daysAgoAt(2, 9), FlightStatus.DELAYED));
    data.add(flight(daysAgoAt(2, 9), FlightStatus.CANCELLED));
    when(flights.findAll(any(Specification.class))).thenReturn(data);

    DelayRiskForecastResponse res =
        service.forecastDelayRisk(new DelayRiskForecastRequest(7, 30, null, null), "supervisor");

    assertThat(res.expectedDelayRatePct()).isEqualTo(20.0);
    assertThat(res.expectedCancellationRatePct()).isEqualTo(10.0);
    assertThat(res.combinedRiskPct()).isEqualTo(30.0);
    assertThat(res.riskLevel()).isEqualTo("ÉLEVÉ"); // 30% >= high threshold 25%
    assertThat(res.byTimeSlot()).hasSize(24);
    assertThat(res.byTimeSlot().get(9).value()).isEqualTo(30.0);
    assertThat(res.advisory().advisory()).isTrue();
    assertThat(res.advisory().humanValidationRequired()).isTrue();
    assertThat(res.type()).isEqualTo(PredictionType.DELAY_RISK);
    assertThat(res.runId()).isNotNull();
    verify(runs).save(any(PredictionRun.class));
  }

  // --- edge case: no history -> zero, still advisory & traceable ------------

  @Test
  void emptyHistoryStillProducesAdvisoryResponse() {
    when(flights.findAll(any(Specification.class))).thenReturn(List.of());

    TrafficForecastResponse res =
        service.forecastTraffic(new TrafficForecastRequest(3, 14, "AF", "ORY"), "planner");

    assertThat(res.historicalFlights()).isZero();
    assertThat(res.averagePerDay()).isZero();
    assertThat(res.daily()).hasSize(3);
    assertThat(res.confidence()).contains("FAIBLE");
    assertThat(res.advisory().advisory()).isTrue();
    verify(runs).save(any(PredictionRun.class));
  }

  // --- clamping (defensive server-side bounds) ------------------------------

  @Test
  void horizonAndLookbackAreClampedToBounds() {
    when(flights.findAll(any(Specification.class))).thenReturn(List.of());

    TrafficForecastResponse res =
        service.forecastTraffic(new TrafficForecastRequest(999, 9999, null, null), "planner");

    assertThat(res.horizonDays()).isEqualTo(30);
    assertThat(res.lookbackDays()).isEqualTo(365);
    assertThat(res.daily()).hasSize(30);
  }
}
