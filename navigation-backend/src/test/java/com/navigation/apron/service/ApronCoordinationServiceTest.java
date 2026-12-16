package com.navigation.apron.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.alerts.domain.Alert;
import com.navigation.alerts.domain.AlertStatus;
import com.navigation.alerts.repository.AlertRepository;
import com.navigation.apron.domain.ApronLog;
import com.navigation.apron.domain.ApronLogCategory;
import com.navigation.apron.domain.CoordinationAction;
import com.navigation.apron.domain.CoordinationStatus;
import com.navigation.apron.domain.CoordinationTarget;
import com.navigation.apron.repository.ApronLogRepository;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pure unit tests for the apron coordination routing state machine (SPEC §8.2), mirroring
 * {@code DocumentValidationServiceImplTest}'s style: mocked repositories, no Spring context.
 */
@ExtendWith(MockitoExtension.class)
class ApronCoordinationServiceTest {

  @Mock private ApronLogRepository logs;
  @Mock private AlertRepository alerts;
  @InjectMocks private ApronCoordinationService service;

  private final UUID logId = UUID.randomUUID();

  private ApronLog entryWith(CoordinationStatus status, CoordinationTarget target) {
    ApronLog e = new ApronLog();
    e.setId(logId);
    e.setCategory(ApronLogCategory.COORDINATION);
    e.setMessage("Retard carburant, besoin d'un point AIS");
    e.setCoordinationStatus(status);
    e.setCoordinationTarget(target);
    return e;
  }

  private void stubLogSave() {
    when(logs.save(any(ApronLog.class))).thenAnswer(inv -> inv.getArgument(0));
  }

  // --- happy path -------------------------------------------------------------

  @Test
  void routeSetsRoutedStateAndRaisesAlert() {
    ApronLog entry = entryWith(null, null);
    when(logs.findById(logId)).thenReturn(Optional.of(entry));
    when(alerts.findByDedupeKey(any())).thenReturn(Optional.empty());
    stubLogSave();

    var result = service.route(logId, CoordinationTarget.AIS, "merci de vérifier le NOTAM", "piste1");

    assertThat(result.coordinationStatus()).isEqualTo(CoordinationStatus.ROUTED);
    assertThat(result.coordinationTarget()).isEqualTo(CoordinationTarget.AIS);
    assertThat(result.coordinationRoutedBy()).isEqualTo("piste1");
    verify(alerts).save(any(Alert.class));
  }

  @Test
  void fullHappyPathRoutedToAcknowledgedToResolved() {
    ApronLog entry = entryWith(null, null);
    when(logs.findById(logId)).thenReturn(Optional.of(entry));
    when(alerts.findByDedupeKey(any())).thenReturn(Optional.empty(), Optional.of(openAlert()));
    stubLogSave();

    assertThat(service.route(logId, CoordinationTarget.QUALITE, null, "piste1").coordinationStatus())
        .isEqualTo(CoordinationStatus.ROUTED);
    assertThat(service.transition(logId, CoordinationAction.ACKNOWLEDGE, null, "qualite1").coordinationStatus())
        .isEqualTo(CoordinationStatus.ACKNOWLEDGED);
    assertThat(service.transition(logId, CoordinationAction.RESOLVE, null, "qualite1").coordinationStatus())
        .isEqualTo(CoordinationStatus.RESOLVED);
    assertThat(entry.getCoordinationRespondedBy()).isEqualTo("qualite1");
  }

  @Test
  void rejectRequiresTheAlertToBeClosed() {
    ApronLog entry = entryWith(CoordinationStatus.ROUTED, CoordinationTarget.RH_FORMATION);
    when(logs.findById(logId)).thenReturn(Optional.of(entry));
    when(alerts.findByDedupeKey(any())).thenReturn(Optional.of(openAlert()));
    stubLogSave();

    var result = service.transition(logId, CoordinationAction.REJECT, "pas notre périmètre", "rh1");

    assertThat(result.coordinationStatus()).isEqualTo(CoordinationStatus.REJECTED);
    assertThat(result.coordinationResolutionNote()).isEqualTo("pas notre périmètre");
    verify(alerts).save(argThatIsAcknowledged());
  }

  @Test
  void reRouteAllowedAfterTerminalState() {
    ApronLog entry = entryWith(CoordinationStatus.REJECTED, CoordinationTarget.AIS);
    when(logs.findById(logId)).thenReturn(Optional.of(entry));
    when(alerts.findByDedupeKey(any())).thenReturn(Optional.empty());
    stubLogSave();

    var result = service.route(logId, CoordinationTarget.ATC, "escaladé vers ATC", "piste1");

    assertThat(result.coordinationStatus()).isEqualTo(CoordinationStatus.ROUTED);
    assertThat(result.coordinationTarget()).isEqualTo(CoordinationTarget.ATC);
  }

  // --- illegal transition (409 conflict) --------------------------------------

  @Test
  void routeWhileAlreadyRoutedIsIllegal() {
    ApronLog entry = entryWith(CoordinationStatus.ROUTED, CoordinationTarget.AIS);
    when(logs.findById(logId)).thenReturn(Optional.of(entry));

    assertThatThrownBy(() -> service.route(logId, CoordinationTarget.QUALITE, null, "piste1"))
        .isInstanceOf(ConflictException.class);
    verify(logs, never()).save(any());
  }

  @Test
  void resolveBeforeAcknowledgeIsIllegal() {
    ApronLog entry = entryWith(CoordinationStatus.ROUTED, CoordinationTarget.AIS);
    when(logs.findById(logId)).thenReturn(Optional.of(entry));

    assertThatThrownBy(() -> service.transition(logId, CoordinationAction.RESOLVE, null, "ais1"))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void acknowledgeOnNeverRoutedEntryIsIllegal() {
    ApronLog entry = entryWith(null, null);
    when(logs.findById(logId)).thenReturn(Optional.of(entry));

    assertThatThrownBy(() -> service.transition(logId, CoordinationAction.ACKNOWLEDGE, null, "ais1"))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void transitionOnMissingLogThrowsNotFound() {
    when(logs.findById(logId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.transition(logId, CoordinationAction.ACKNOWLEDGE, null, "ais1"))
        .isInstanceOf(NotFoundException.class);
  }

  // --- validation failure ------------------------------------------------------

  @Test
  void rejectRequiresReason() {
    assertThatThrownBy(() -> service.transition(logId, CoordinationAction.REJECT, "   ", "ais1"))
        .isInstanceOf(IllegalArgumentException.class);
    verify(logs, never()).save(any());
  }

  // --- inbox --------------------------------------------------------------------

  @Test
  void inboxWithNoMatchingTargetsSkipsTheRepository() {
    var page = service.inbox(Set.of(), null, 0, 50);

    assertThat(page.content()).isEmpty();
    assertThat(page.total()).isZero();
    verify(logs, never()).findAll(any(org.springframework.data.jpa.domain.Specification.class),
        any(org.springframework.data.domain.Pageable.class));
  }

  private static Alert openAlert() {
    Alert a = new Alert();
    a.setStatus(AlertStatus.OPEN);
    return a;
  }

  private static Alert argThatIsAcknowledged() {
    return org.mockito.ArgumentMatchers.argThat(a -> a.getStatus() == AlertStatus.ACKNOWLEDGED);
  }
}
