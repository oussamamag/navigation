package com.navigation.alerts.service;

import com.navigation.admin.domain.AlertSettings;
import com.navigation.admin.repository.AlertSettingsRepository;
import com.navigation.agents.domain.Certification;
import com.navigation.agents.domain.ExpiryStatus;
import com.navigation.agents.domain.MedicalVisit;
import com.navigation.agents.repository.CertificationRepository;
import com.navigation.agents.repository.MedicalVisitRepository;
import com.navigation.alerts.domain.Alert;
import com.navigation.alerts.domain.AlertSeverity;
import com.navigation.alerts.domain.AlertType;
import com.navigation.alerts.event.CriticalAlertRaisedEvent;
import com.navigation.alerts.repository.AlertRepository;
import com.navigation.apron.domain.ApronLogCategory;
import com.navigation.apron.domain.ApronSeverity;
import com.navigation.apron.repository.ApronLogRepository;
import com.navigation.documents.domain.Document;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.FlightRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scans live sources and materializes alerts, deduplicated by a natural key so each scan is
 * idempotent. Runs on a schedule and on demand (POST /alerts/refresh). Closes the certification
 * pre-expiry alerts deferred from Phase 1C.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlertGenerator {

  private final AlertRepository alerts;
  private final CertificationRepository certifications;
  private final FlightRepository flights;
  private final ApronLogRepository apronLog;
  private final DocumentRepository documents;
  private final MedicalVisitRepository medicalVisits;
  private final AlertSettingsRepository alertSettings;
  private final ApplicationEventPublisher events;

  // YAML fallback defaults (Admin module, SPEC §3.11/§9.3): used only if the admin-configurable
  // alert_settings row is ever missing. In normal operation the DB row (seeded by Liquibase
  // 0025-alert-settings, editable via PUT /api/v1/admin/settings/alerts) wins.
  @Value("${navigation.certifications.expiry-warning-days:30}")
  private int defaultWarningDays;

  @Value("${navigation.ais.expiry-warning-days:30}")
  private int defaultAisWarningDays;

  @Value("${navigation.medical-visits.due-warning-days:30}")
  private int defaultMedicalVisitWarningDays;

  @Value("${navigation.documents.retention-days:1095}")
  private int defaultDocumentRetentionDays;

  // Déclenché par le job Spring Batch alertScanJob (voir alerts.batch.AlertScanScheduler).
  @Transactional
  public int generateAll() {
    // Re-read the admin-configurable thresholds on every scan (not just at startup) so a change
    // made via PUT /api/v1/admin/settings/alerts takes effect on the next run (SPEC §9.3).
    AlertSettings settings = alertSettings.findFirstByOrderByCreatedAtAsc().orElse(null);
    int warningDays = settings == null ? defaultWarningDays : settings.getCertificationsExpiryWarningDays();
    int aisWarningDays = settings == null ? defaultAisWarningDays : settings.getAisExpiryWarningDays();
    int medicalVisitWarningDays =
        settings == null ? defaultMedicalVisitWarningDays : settings.getMedicalVisitDueWarningDays();
    int documentRetentionDays =
        settings == null ? defaultDocumentRetentionDays : settings.getDocumentRetentionDays();

    int created = scanCertifications(warningDays) + scanFlights() + scanIncidents()
        + scanAisDocuments(aisWarningDays) + scanMedicalVisits(medicalVisitWarningDays)
        + scanDocumentRetention(documentRetentionDays);
    if (created > 0) {
      log.info("Alert scan created {} new alert(s)", created);
    }
    return created;
  }

  private int scanCertifications(int warningDays) {
    LocalDate today = LocalDate.now();
    List<Certification> soon =
        certifications.findByExpiryDateLessThanEqualOrderByExpiryDateAsc(today.plusDays(warningDays));
    int n = 0;
    for (Certification c : soon) {
      ExpiryStatus s = ExpiryStatus.of(c.getExpiryDate(), today, warningDays);
      boolean expired = s == ExpiryStatus.EXPIRED;
      var a = c.getAgent();
      String who = a.getMatricule() + " — " + a.getFirstName() + " " + a.getLastName();
      String key = "CERT:" + c.getId() + ':' + (expired ? "EXPIRED" : "EXPIRING");
      n += createIfNew(key,
          expired ? AlertType.CERT_EXPIRED : AlertType.CERT_EXPIRING,
          expired ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
          expired ? "Certification expirée" : "Certification à échéance",
          who + " · " + c.getType().getName() + " · échéance " + c.getExpiryDate(),
          a.getMatricule());
    }
    return n;
  }

  private int scanFlights() {
    List<Flight> flagged = flights.findAll((root, q, cb) ->
        root.get("status").in(FlightStatus.DELAYED, FlightStatus.CANCELLED));
    int n = 0;
    for (Flight f : flagged) {
      boolean cancelled = f.getStatus() == FlightStatus.CANCELLED;
      String key = "FLIGHT:" + f.getId() + ':' + f.getStatus();
      n += createIfNew(key,
          cancelled ? AlertType.FLIGHT_CANCELLED : AlertType.FLIGHT_DELAYED,
          cancelled ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
          cancelled ? "Vol annulé" : "Vol retardé",
          f.getFlightNumber() + " · " + f.getOrigin().getCode() + " → " + f.getDestination().getCode(),
          f.getFlightNumber());
    }
    return n;
  }

  private int scanIncidents() {
    var incidents = apronLog.findAll((root, q, cb) -> cb.and(
        cb.equal(root.get("category"), ApronLogCategory.INCIDENT),
        root.get("severity").in(ApronSeverity.WARNING, ApronSeverity.CRITICAL)));
    int n = 0;
    for (var e : incidents) {
      boolean critical = e.getSeverity() == ApronSeverity.CRITICAL;
      String key = "APRON:" + e.getId();
      n += createIfNew(key, AlertType.APRON_INCIDENT,
          critical ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
          "Incident piste",
          e.getMessage() + (e.getFlightNumber() == null ? "" : " (" + e.getFlightNumber() + ")"),
          e.getFlightNumber());
    }
    return n;
  }

  /**
   * AIS expiry / revision alerts (SPEC §3.5). Expiring or expired typed AIS documents raise an
   * alert; documents carrying a revision label raise an informational revision-available signal.
   * Same dedupe-key idempotence as the other scans.
   */
  private int scanAisDocuments(int aisWarningDays) {
    LocalDate today = LocalDate.now();
    int n = 0;
    for (Document d : documents.findAisExpiringOnOrBefore(today.plusDays(aisWarningDays))) {
      boolean expired = d.getExpiryDate().isBefore(today);
      String key = "AIS:" + d.getId() + ':' + (expired ? "EXPIRED" : "EXPIRING");
      String ref = d.getReference() == null ? d.getTitle() : d.getReference();
      n += createIfNew(key,
          expired ? AlertType.AIS_EXPIRED : AlertType.AIS_EXPIRING,
          expired ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
          expired ? "Document AIS expiré" : "Document AIS à échéance",
          d.getAisType() + " · " + ref + " · échéance " + d.getExpiryDate(),
          ref);
    }
    for (Document d : documents.findAisWithRevision()) {
      // One signal per (document, revision label); a new revision label produces a fresh alert.
      String key = "AIS_REV:" + d.getId() + ':' + d.getRevision();
      String ref = d.getReference() == null ? d.getTitle() : d.getReference();
      n += createIfNew(key, AlertType.AIS_REVISION, AlertSeverity.INFO,
          "Révision AIS disponible",
          d.getAisType() + " · " + ref + " · révision " + d.getRevision(),
          ref);
    }
    return n;
  }

  /**
   * Medical fitness ("visite médicale") due-date alerts (SPEC §8.5), parallel to
   * {@link #scanCertifications(int)}: only each agent's most recent visit is considered, so a
   * superseded past visit never re-raises an alert once a newer one has been recorded.
   */
  private int scanMedicalVisits(int medicalVisitWarningDays) {
    LocalDate today = LocalDate.now();
    List<MedicalVisit> due =
        medicalVisits.findLatestPerAgentDueOnOrBefore(today.plusDays(medicalVisitWarningDays));
    int n = 0;
    for (MedicalVisit v : due) {
      boolean expired = v.getNextDueDate().isBefore(today);
      var a = v.getAgent();
      String who = a.getMatricule() + " — " + a.getFirstName() + " " + a.getLastName();
      String key = "MEDVISIT:" + v.getId() + ':' + (expired ? "EXPIRED" : "DUE");
      n += createIfNew(key, AlertType.MEDICAL_VISIT_DUE,
          expired ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
          expired ? "Visite médicale expirée" : "Visite médicale à échéance",
          who + " · prochaine visite " + v.getNextDueDate(),
          a.getMatricule());
    }
    return n;
  }

  /**
   * Document retention (SPEC §8.6 "archivage"): PUBLISHED/REJECTED documents past the
   * admin-configured retention window raise an informational alert for a human to review and
   * archive via {@code POST /documents/{id}/archive} — mirroring every other scan here, this
   * generator only ever raises an alert, it never archives anything itself.
   */
  private int scanDocumentRetention(int documentRetentionDays) {
    java.time.Instant cutoff = java.time.Instant.now().minus(documentRetentionDays, java.time.temporal.ChronoUnit.DAYS);
    int n = 0;
    for (Document d : documents.findRetentionCandidates(cutoff)) {
      String key = "DOC_RETENTION:" + d.getId();
      n += createIfNew(key, AlertType.DOCUMENT_RETENTION_DUE, AlertSeverity.INFO,
          "Document éligible à l'archivage",
          d.getTitle() + " · " + d.getValidationState() + " · dernière modification "
              + d.getUpdatedAt(),
          d.getTitle());
    }
    return n;
  }

  private int createIfNew(String dedupeKey, AlertType type, AlertSeverity severity,
      String title, String message, String sourceRef) {
    if (alerts.existsByDedupeKey(dedupeKey)) {
      return 0;
    }
    Alert alert = new Alert();
    alert.setDedupeKey(dedupeKey);
    alert.setType(type);
    alert.setSeverity(severity);
    alert.setTitle(title);
    alert.setMessage(message);
    alert.setSourceRef(sourceRef);
    Alert saved = alerts.save(alert);
    if (severity == AlertSeverity.CRITICAL) {
      // Notified after commit by WebhookNotifier (SPEC cahier des charges §9.5) — only CRITICAL,
      // so a dormant third-party endpoint is only woken up for something that needs attention.
      events.publishEvent(new CriticalAlertRaisedEvent(saved.getId(), type, severity, title,
          message, sourceRef, Instant.now()));
    }
    return 1;
  }
}
