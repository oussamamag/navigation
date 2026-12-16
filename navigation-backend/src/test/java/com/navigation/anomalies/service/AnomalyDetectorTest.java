package com.navigation.anomalies.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.admin.repository.AnomalyDetectionSettingsRepository;
import com.navigation.anomalies.domain.Anomaly;
import com.navigation.anomalies.domain.AnomalyReviewStatus;
import com.navigation.anomalies.domain.AnomalyType;
import com.navigation.anomalies.repository.AnomalyRepository;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.FlightRepository;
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
 * Unit tests for the explainable anomaly heuristics. The repository is mocked, so these assert the
 * detection maths/rules, that every candidate is born {@code NEW} with its explanation (governance,
 * SPEC §6.2), and that the dedupe key makes a re-scan idempotent.
 */
@ExtendWith(MockitoExtension.class)
class AnomalyDetectorTest {

  @Mock private AnomalyRepository anomalies;
  @Mock private FlightRepository flights;
  @Mock private AnomalyDetectionSettingsRepository anomalySettings;

  private AnomalyDetector detector;

  @BeforeEach
  void setUp() {
    detector = new AnomalyDetector(anomalies, flights, anomalySettings);
    // anomalySettings is left unstubbed -> findFirstByOrderByCreatedAtAsc() returns
    // Optional.empty() (Mockito's default answer for Optional-returning methods), so the
    // detector falls back to these YAML-default fields, exactly as before this dependency existed.
    ReflectionTestUtils.setField(detector, "defaultLookbackDays", 30);
    ReflectionTestUtils.setField(detector, "defaultOutlierSigma", 3.0);
    ReflectionTestUtils.setField(detector, "defaultMinDelayMinutes", 60);
  }

  private static Instant daysAgoAt(int days, int hour) {
    return LocalDate.now(ZoneOffset.UTC).minusDays(days).atTime(hour, 0).toInstant(ZoneOffset.UTC);
  }

  private static Flight flight(String number, FlightStatus status) {
    Flight f = new Flight();
    f.setId(UUID.randomUUID());
    f.setFlightNumber(number);
    f.setStatus(status);
    return f;
  }

  // --- data consistency: arrival before departure --------------------------

  @Test
  void flagsArrivalBeforeDeparture() {
    Flight f = flight("AF100", FlightStatus.LANDED);
    f.setActualDeparture(daysAgoAt(2, 12));
    f.setActualArrival(daysAgoAt(2, 10)); // arrival BEFORE departure
    when(flights.findAll(any(Specification.class))).thenReturn(List.of(f));
    when(anomalies.existsByDedupeKey(anyString())).thenReturn(false);

    int created = detector.generateAll();

    assertThat(created).isEqualTo(1);
    ArgumentCaptor<Anomaly> captor = ArgumentCaptor.forClass(Anomaly.class);
    verify(anomalies).save(captor.capture());
    Anomaly a = captor.getValue();
    assertThat(a.getType()).isEqualTo(AnomalyType.ARRIVAL_BEFORE_DEPARTURE);
    // Governance: born NEW, explained, non-critical.
    assertThat(a.getReviewStatus()).isEqualTo(AnomalyReviewStatus.NEW);
    assertThat(a.getReviewedBy()).isNull();
    assertThat(a.getMetric()).contains("antérieure");
    assertThat(a.getDedupeKey()).isEqualTo("TIME_ORDER:" + f.getId());
  }

  // --- data completeness: completed flight missing times -------------------

  @Test
  void flagsLandedFlightMissingActualTimes() {
    Flight f = flight("AF200", FlightStatus.LANDED); // no actual departure/arrival set
    when(flights.findAll(any(Specification.class))).thenReturn(List.of(f));
    when(anomalies.existsByDedupeKey(anyString())).thenReturn(false);

    detector.generateAll();

    ArgumentCaptor<Anomaly> captor = ArgumentCaptor.forClass(Anomaly.class);
    verify(anomalies).save(captor.capture());
    assertThat(captor.getValue().getType()).isEqualTo(AnomalyType.MISSING_COMPLETION_DATA);
    assertThat(captor.getValue().getMetric()).contains("départ réel").contains("arrivée réelle");
  }

  // --- statistical outlier: departure delay --------------------------------

  @Test
  void flagsDelayOutlierAgainstHistoricalBaseline() {
    List<Flight> data = new ArrayList<>();
    // Baseline: 20 flights with a tight ~10 min delay (low variance).
    for (int i = 0; i < 20; i++) {
      Flight f = flight("BASE" + i, FlightStatus.LANDED);
      f.setScheduledDeparture(daysAgoAt(3, 8));
      f.setActualDeparture(daysAgoAt(3, 8).plusSeconds(10 * 60L)); // 10 min
      f.setActualArrival(daysAgoAt(3, 10));
      data.add(f);
    }
    // One clear outlier: 200 min late — well beyond mean + 3σ of the baseline.
    Flight out = flight("AF999", FlightStatus.LANDED);
    out.setScheduledDeparture(daysAgoAt(2, 8));
    out.setActualDeparture(daysAgoAt(2, 8).plusSeconds(200 * 60L));
    out.setActualArrival(daysAgoAt(2, 14));
    data.add(out);

    when(flights.findAll(any(Specification.class))).thenReturn(data);
    when(anomalies.existsByDedupeKey(anyString())).thenReturn(false);

    detector.generateAll();

    ArgumentCaptor<Anomaly> captor = ArgumentCaptor.forClass(Anomaly.class);
    verify(anomalies).save(captor.capture());
    Anomaly a = captor.getValue();
    assertThat(a.getType()).isEqualTo(AnomalyType.OUTLIER_DELAY);
    assertThat(a.getSourceRef()).isEqualTo("AF999");
    assertThat(a.getMetric()).contains("seuil").contains("moyenne");
    assertThat(a.getReviewStatus()).isEqualTo(AnomalyReviewStatus.NEW);
  }

  @Test
  void skewedDelaysDoNotMaskEachOtherThanksToTheMedianAndMad() {
    // 40 vols avec un petit retard (5 à 14 min) + 3 gros retards (90, 100, 240 min).
    // Avec moyenne + 3σ, les gros retards gonflent la moyenne et l'écart-type (≈ 19 + 3×38 ≈ 135
    // min) : seul le retard de 240 min serait signalé, 90 et 100 seraient « masqués ».
    // Avec médiane + 3×1,4826×MAD (≈ 10 + 13 min, puis plancher 60 min), les trois sont signalés.
    List<Flight> data = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      Flight f = flight("BASE" + i, FlightStatus.LANDED);
      f.setScheduledDeparture(daysAgoAt(3, 8));
      f.setActualDeparture(daysAgoAt(3, 8).plusSeconds((5 + i % 10) * 60L));
      f.setActualArrival(daysAgoAt(3, 10));
      data.add(f);
    }
    for (int[] late : new int[][] {{90, 1}, {100, 2}, {240, 3}}) {
      Flight f = flight("AF90" + late[1], FlightStatus.LANDED);
      f.setScheduledDeparture(daysAgoAt(2, 8));
      f.setActualDeparture(daysAgoAt(2, 8).plusSeconds(late[0] * 60L));
      f.setActualArrival(daysAgoAt(2, 14));
      data.add(f);
    }
    when(flights.findAll(any(Specification.class))).thenReturn(data);
    when(anomalies.existsByDedupeKey(anyString())).thenReturn(false);

    detector.generateAll();

    ArgumentCaptor<Anomaly> captor = ArgumentCaptor.forClass(Anomaly.class);
    verify(anomalies, times(3)).save(captor.capture());
    assertThat(captor.getAllValues()).extracting(Anomaly::getSourceRef)
        .containsExactlyInAnyOrder("AF901", "AF902", "AF903");
    assertThat(captor.getAllValues().get(0).getMetric()).contains("médiane").contains("MAD");
  }

  @Test
  void medianOfOddAndEvenSamples() {
    assertThat(AnomalyDetector.median(new double[] {5, 1, 3})).isEqualTo(3.0);
    assertThat(AnomalyDetector.median(new double[] {4, 1, 3, 2})).isEqualTo(2.5);
  }

  // --- idempotence: existing dedupe key -> no duplicate --------------------

  @Test
  void doesNotDuplicateWhenDedupeKeyExists() {
    Flight f = flight("AF300", FlightStatus.LANDED);
    f.setActualDeparture(daysAgoAt(1, 12));
    f.setActualArrival(daysAgoAt(1, 10));
    when(flights.findAll(any(Specification.class))).thenReturn(List.of(f));
    when(anomalies.existsByDedupeKey(anyString())).thenReturn(true); // already flagged

    int created = detector.generateAll();

    assertThat(created).isZero();
    verify(anomalies, never()).save(any());
  }

  // --- nothing to flag ------------------------------------------------------

  @Test
  void cleanDataProducesNoCandidates() {
    Flight f = flight("AF400", FlightStatus.LANDED);
    f.setScheduledDeparture(daysAgoAt(2, 8));
    f.setActualDeparture(daysAgoAt(2, 8));
    f.setActualArrival(daysAgoAt(2, 10));
    when(flights.findAll(any(Specification.class))).thenReturn(List.of(f));

    int created = detector.generateAll();

    assertThat(created).isZero();
    verify(anomalies, never()).save(any());
    verify(anomalies, times(0)).save(any(Anomaly.class));
  }

  // --- admin-configurable thresholds (SPEC §9.3) ----------------------------

  @Test
  void usesAdminConfiguredMinDelayFloorOverTheYamlDefaultWhenSettingsRowExists() {
    // The DB-backed setting raises the floor well above this flight's delay, so with the
    // admin override in effect this flight must NOT be flagged even though it would be under
    // the 60-minute YAML default used by the other tests in this file.
    com.navigation.admin.domain.AnomalyDetectionSettings settings =
        new com.navigation.admin.domain.AnomalyDetectionSettings();
    settings.setLookbackDays(30);
    settings.setOutlierSigma(3.0);
    settings.setMinDelayMinutes(500); // well above the 90 min delay below
    when(anomalySettings.findFirstByOrderByCreatedAtAsc()).thenReturn(java.util.Optional.of(settings));

    List<Flight> data = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      Flight f = flight("BASE" + i, FlightStatus.LANDED);
      f.setScheduledDeparture(daysAgoAt(3, 8));
      f.setActualDeparture(daysAgoAt(3, 8).plusSeconds(10 * 60L));
      f.setActualArrival(daysAgoAt(3, 10));
      data.add(f);
    }
    Flight borderline = flight("AF777", FlightStatus.LANDED);
    borderline.setScheduledDeparture(daysAgoAt(2, 8));
    borderline.setActualDeparture(daysAgoAt(2, 8).plusSeconds(90 * 60L)); // 90 min
    borderline.setActualArrival(daysAgoAt(2, 10));
    data.add(borderline);

    when(flights.findAll(any(Specification.class))).thenReturn(data);

    int created = detector.generateAll();

    assertThat(created).isZero();
    verify(anomalies, never()).save(any());
  }
}
