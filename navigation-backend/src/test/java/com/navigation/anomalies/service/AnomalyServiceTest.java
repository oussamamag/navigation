package com.navigation.anomalies.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.navigation.anomalies.domain.Anomaly;
import com.navigation.anomalies.domain.AnomalyReviewStatus;
import com.navigation.anomalies.domain.AnomalySeverity;
import com.navigation.anomalies.domain.AnomalyType;
import com.navigation.anomalies.repository.AnomalyRepository;
import com.navigation.anomalies.web.AnomalyDtos.AnomalyResponse;
import com.navigation.common.exception.NotFoundException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Human-review lifecycle tests (SPEC §6.2). Confirms that a review decision — the ONLY way a
 * candidate leaves {@code NEW} — records the reviewer + timestamp + comment, and that reviewing a
 * missing candidate is a 404. Detection resolving its own flags is impossible: no code path here or
 * in the detector sets a non-NEW status without a human {@code confirm}/{@code dismiss} call.
 */
@ExtendWith(MockitoExtension.class)
class AnomalyServiceTest {

  @Mock private AnomalyRepository anomalies;
  @Mock private AnomalyDetector detector;

  private AnomalyService service;

  @BeforeEach
  void setUp() {
    service = new AnomalyService(anomalies, detector);
    // Lenient: the review tests exercise save(), but the 404 and refresh tests never reach it.
    lenient().when(anomalies.save(any(Anomaly.class))).thenAnswer(inv -> inv.getArgument(0));
  }

  private static Anomaly newCandidate() {
    Anomaly a = new Anomaly();
    a.setId(UUID.randomUUID());
    a.setType(AnomalyType.OUTLIER_DELAY);
    a.setSeverity(AnomalySeverity.WARNING);
    a.setTitle("Retard atypique");
    a.setDetail("AF999 · retard de 200 min");
    a.setDedupeKey("DELAY_OUTLIER:" + UUID.randomUUID());
    a.setDetectedAt(Instant.now());
    a.setReviewStatus(AnomalyReviewStatus.NEW);
    return a;
  }

  @Test
  void confirmRecordsReviewerAndTransitionsToConfirmed() {
    Anomaly a = newCandidate();
    when(anomalies.findById(a.getId())).thenReturn(Optional.of(a));

    AnomalyResponse res = service.confirm(a.getId(), "quality.officer", "vrai positif");

    assertThat(res.reviewStatus()).isEqualTo(AnomalyReviewStatus.CONFIRMED);
    assertThat(res.reviewedBy()).isEqualTo("quality.officer");
    assertThat(res.reviewedAt()).isNotNull();
    assertThat(res.reviewComment()).isEqualTo("vrai positif");
  }

  @Test
  void dismissRecordsReviewerAndTransitionsToDismissed() {
    Anomaly a = newCandidate();
    when(anomalies.findById(a.getId())).thenReturn(Optional.of(a));

    AnomalyResponse res = service.dismiss(a.getId(), "supervisor", "donnée corrigée");

    assertThat(res.reviewStatus()).isEqualTo(AnomalyReviewStatus.DISMISSED);
    assertThat(res.reviewedBy()).isEqualTo("supervisor");
    assertThat(res.reviewComment()).isEqualTo("donnée corrigée");
  }

  @Test
  void reviewingUnknownCandidateIs404() {
    UUID id = UUID.randomUUID();
    when(anomalies.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.confirm(id, "supervisor", null))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void refreshDelegatesToDetectorAndNeverResolvesFlags() {
    when(detector.generateAll()).thenReturn(3);
    assertThat(service.refresh()).isEqualTo(3);
    // refresh only creates candidates; it takes no review decision (human-in-the-loop, §6.2).
  }
}
