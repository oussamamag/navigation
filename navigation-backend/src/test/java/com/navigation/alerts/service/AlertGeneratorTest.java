package com.navigation.alerts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.admin.domain.AlertSettings;
import com.navigation.admin.repository.AlertSettingsRepository;
import com.navigation.agents.repository.CertificationRepository;
import com.navigation.agents.repository.MedicalVisitRepository;
import com.navigation.alerts.domain.Alert;
import com.navigation.alerts.domain.AlertSeverity;
import com.navigation.alerts.domain.AlertType;
import com.navigation.alerts.event.CriticalAlertRaisedEvent;
import com.navigation.alerts.repository.AlertRepository;
import com.navigation.apron.repository.ApronLogRepository;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.ValidationState;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.flights.repository.FlightRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Covers the document-retention scan added for SPEC §8.6 "archivage": a PUBLISHED/REJECTED
 * document past the admin-configured retention window raises a DOCUMENT_RETENTION_DUE alert
 * (never archived automatically — same human-in-the-loop convention as every other scan here).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AlertGeneratorTest {

  @Mock private AlertRepository alerts;
  @Mock private CertificationRepository certifications;
  @Mock private FlightRepository flights;
  @Mock private ApronLogRepository apronLog;
  @Mock private DocumentRepository documents;
  @Mock private MedicalVisitRepository medicalVisits;
  @Mock private AlertSettingsRepository alertSettings;
  @Mock private ApplicationEventPublisher events;

  private AlertGenerator generator;

  @BeforeEach
  void setUp() {
    generator = new AlertGenerator(
        alerts, certifications, flights, apronLog, documents, medicalVisits, alertSettings, events);
    when(certifications.findByExpiryDateLessThanEqualOrderByExpiryDateAsc(any()))
        .thenReturn(List.of());
    when(flights.findAll(any(org.springframework.data.jpa.domain.Specification.class)))
        .thenReturn(List.of());
    when(apronLog.findAll(any(org.springframework.data.jpa.domain.Specification.class)))
        .thenReturn(List.of());
    when(documents.findAisExpiringOnOrBefore(any())).thenReturn(List.of());
    when(documents.findAisWithRevision()).thenReturn(List.of());
    when(medicalVisits.findLatestPerAgentDueOnOrBefore(any())).thenReturn(List.of());
  }

  private Document published(String title, Instant updatedAt) {
    Document d = new Document();
    d.setId(java.util.UUID.randomUUID());
    d.setTitle(title);
    d.setValidationState(ValidationState.PUBLISHED);
    d.setUpdatedAt(updatedAt);
    return d;
  }

  @Test
  void raisesRetentionAlertForDocumentPastConfiguredWindow() {
    AlertSettings settings = new AlertSettings();
    settings.setCertificationsExpiryWarningDays(30);
    settings.setAisExpiryWarningDays(30);
    settings.setMedicalVisitDueWarningDays(30);
    settings.setDocumentRetentionDays(365);
    when(alertSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(settings));

    Document stale = published("AIP GEN 1.1", Instant.now().minus(400, java.time.temporal.ChronoUnit.DAYS));
    when(documents.findRetentionCandidates(any())).thenReturn(List.of(stale));
    when(alerts.existsByDedupeKey(anyString())).thenReturn(false);

    int created = generator.generateAll();

    assertThat(created).isEqualTo(1);
    ArgumentCaptor<Alert> captor = ArgumentCaptor.forClass(Alert.class);
    verify(alerts).save(captor.capture());
    Alert saved = captor.getValue();
    assertThat(saved.getType()).isEqualTo(AlertType.DOCUMENT_RETENTION_DUE);
    assertThat(saved.getDedupeKey()).isEqualTo("DOC_RETENTION:" + stale.getId());
  }

  @Test
  void doesNotDuplicateAnAlreadyRaisedRetentionAlert() {
    AlertSettings settings = new AlertSettings();
    settings.setDocumentRetentionDays(365);
    when(alertSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(settings));

    Document stale = published("AIC 03/26", Instant.now().minus(400, java.time.temporal.ChronoUnit.DAYS));
    when(documents.findRetentionCandidates(any())).thenReturn(List.of(stale));
    when(alerts.existsByDedupeKey("DOC_RETENTION:" + stale.getId())).thenReturn(true);

    int created = generator.generateAll();

    assertThat(created).isZero();
    verify(alerts, never()).save(any());
  }

  @Test
  void fallsBackToYamlDefaultWhenSettingsRowIsMissing() {
    when(alertSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.empty());
    when(documents.findRetentionCandidates(any())).thenReturn(List.of());

    assertThat(generator.generateAll()).isZero();
    verify(documents).findRetentionCandidates(any());
  }

  // --- CriticalAlertRaisedEvent (cahier des charges §9.5, consumed by WebhookNotifier) ----------

  @Test
  void publishesCriticalAlertEventForACriticalIncident() {
    when(alertSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.empty());
    when(documents.findRetentionCandidates(any())).thenReturn(List.of());

    com.navigation.apron.domain.ApronLog incident = new com.navigation.apron.domain.ApronLog();
    incident.setId(java.util.UUID.randomUUID());
    incident.setCategory(com.navigation.apron.domain.ApronLogCategory.INCIDENT);
    incident.setSeverity(com.navigation.apron.domain.ApronSeverity.CRITICAL);
    incident.setMessage("FOD on runway 14L");
    incident.setFlightNumber("AF123");
    when(apronLog.findAll(any(org.springframework.data.jpa.domain.Specification.class)))
        .thenReturn(List.of(incident));
    when(alerts.existsByDedupeKey(anyString())).thenReturn(false);
    when(alerts.save(any(Alert.class))).thenAnswer(inv -> {
      Alert a = inv.getArgument(0);
      a.setId(java.util.UUID.randomUUID());
      return a;
    });

    int created = generator.generateAll();

    assertThat(created).isEqualTo(1);
    ArgumentCaptor<CriticalAlertRaisedEvent> captor =
        ArgumentCaptor.forClass(CriticalAlertRaisedEvent.class);
    verify(events).publishEvent(captor.capture());
    assertThat(captor.getValue().severity()).isEqualTo(AlertSeverity.CRITICAL);
    assertThat(captor.getValue().type()).isEqualTo(AlertType.APRON_INCIDENT);
  }

  @Test
  void doesNotPublishAnEventForAnInfoSeverityAlert() {
    AlertSettings settings = new AlertSettings();
    settings.setDocumentRetentionDays(365);
    when(alertSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(settings));

    Document stale = published("AIC 03/26", Instant.now().minus(400, java.time.temporal.ChronoUnit.DAYS));
    when(documents.findRetentionCandidates(any())).thenReturn(List.of(stale));
    when(alerts.existsByDedupeKey(anyString())).thenReturn(false);
    when(alerts.save(any(Alert.class))).thenAnswer(inv -> {
      Alert a = inv.getArgument(0);
      a.setId(java.util.UUID.randomUUID());
      return a;
    });

    int created = generator.generateAll();

    assertThat(created).isEqualTo(1);
    verify(events, never()).publishEvent(any());
  }
}
