package com.navigation.agents.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.agents.domain.Agent;
import com.navigation.agents.domain.Certification;
import com.navigation.agents.domain.CertificationRenewal;
import com.navigation.agents.domain.CertificationType;
import com.navigation.agents.domain.MedicalVisitResult;
import com.navigation.agents.domain.TrainingOutcome;
import com.navigation.agents.repository.AgentRepository;
import com.navigation.agents.repository.CertificationRenewalRepository;
import com.navigation.agents.repository.CertificationRepository;
import com.navigation.agents.repository.CertificationTypeRepository;
import com.navigation.agents.repository.MedicalVisitRepository;
import com.navigation.agents.repository.OrgServiceRepository;
import com.navigation.agents.repository.TrainingRepository;
import com.navigation.agents.web.CertificationRequest;
import com.navigation.agents.web.MedicalVisitRequest;
import com.navigation.agents.web.TrainingRequest;
import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.storage.DocumentStorage;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Closes the SPEC §8.5 traceability gaps: renewal history is logged on certification date
 * changes, medical visits and trainings are appended per agent, and a certification without an
 * agent/certification record is rejected (404) rather than silently creating orphan rows.
 */
@ExtendWith(MockitoExtension.class)
class AgentServiceImplRenewalAndTrackingTest {

  @Mock private AgentRepository agents;
  @Mock private CertificationRepository certifications;
  @Mock private OrgServiceRepository services;
  @Mock private CertificationTypeRepository types;
  @Mock private CertificationRenewalRepository renewals;
  @Mock private MedicalVisitRepository medicalVisits;
  @Mock private TrainingRepository trainings;
  @Mock private DocumentStorage storage;

  private AgentServiceImpl service;

  @BeforeEach
  void setUp() {
    service = new AgentServiceImpl(
        agents, certifications, services, types, renewals, medicalVisits, trainings, storage,
        new AuditChangeTracker());
    ReflectionTestUtils.setField(service, "warningDays", 30);
  }

  private static Agent agent() {
    Agent a = new Agent();
    a.setId(UUID.randomUUID());
    a.setMatricule("AG001");
    a.setFirstName("Yacine");
    a.setLastName("Kaci");
    return a;
  }

  private static Certification cert(Agent a, LocalDate issue, LocalDate expiry) {
    Certification c = new Certification();
    c.setId(UUID.randomUUID());
    c.setAgent(a);
    CertificationType t = new CertificationType();
    t.setCode("MEDICAL");
    t.setName("Aptitude médicale");
    c.setType(t);
    c.setIssueDate(issue);
    c.setExpiryDate(expiry);
    return c;
  }

  // --- renewal history (happy path) ------------------------------------------

  @Test
  void updatingExpiryDateLogsARenewalRow() {
    Agent a = agent();
    Certification c = cert(a, LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1));
    when(certifications.findById(c.getId())).thenReturn(Optional.of(c));
    when(types.findByCode("MEDICAL")).thenReturn(Optional.of(c.getType()));
    lenient().when(certifications.save(any())).thenAnswer(inv -> inv.getArgument(0));

    service.updateCertification(c.getId(),
        new CertificationRequest("MEDICAL", null, LocalDate.of(2024, 1, 1),
            LocalDate.of(2026, 1, 1), null));

    ArgumentCaptor<CertificationRenewal> captor = ArgumentCaptor.forClass(CertificationRenewal.class);
    verify(renewals).save(captor.capture());
    CertificationRenewal saved = captor.getValue();
    assertThat(saved.getPreviousExpiryDate()).isEqualTo(LocalDate.of(2025, 1, 1));
    assertThat(saved.getNewExpiryDate()).isEqualTo(LocalDate.of(2026, 1, 1));
    assertThat(saved.getRenewedAt()).isNotNull();
  }

  @Test
  void updatingWithUnchangedDatesLogsNoRenewal() {
    Agent a = agent();
    Certification c = cert(a, LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1));
    when(certifications.findById(c.getId())).thenReturn(Optional.of(c));
    when(types.findByCode("MEDICAL")).thenReturn(Optional.of(c.getType()));
    lenient().when(certifications.save(any())).thenAnswer(inv -> inv.getArgument(0));

    service.updateCertification(c.getId(),
        new CertificationRequest("MEDICAL", "ref-1", LocalDate.of(2024, 1, 1),
            LocalDate.of(2025, 1, 1), "same dates, different reference"));

    verify(renewals, org.mockito.Mockito.never()).save(any());
  }

  @Test
  void renewalsOfUnknownCertificationIs404() {
    UUID id = UUID.randomUUID();
    when(certifications.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.renewals(id)).isInstanceOf(NotFoundException.class);
  }

  // --- medical visits (happy path + not-found) -------------------------------

  @Test
  void addMedicalVisitPersistsAgainstTheAgent() {
    Agent a = agent();
    when(agents.findById(a.getId())).thenReturn(Optional.of(a));
    when(medicalVisits.save(any())).thenAnswer(inv -> inv.getArgument(0));

    var response = service.addMedicalVisit(a.getId(),
        new MedicalVisitRequest(LocalDate.of(2026, 1, 10), "Dr Amrani",
            MedicalVisitResult.APTE_AVEC_RESTRICTION, "Lunettes de vue", LocalDate.of(2027, 1, 10)));

    assertThat(response.result()).isEqualTo(MedicalVisitResult.APTE_AVEC_RESTRICTION);
    assertThat(response.restrictions()).isEqualTo("Lunettes de vue");
  }

  @Test
  void addMedicalVisitForUnknownAgentIs404() {
    UUID id = UUID.randomUUID();
    when(agents.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.addMedicalVisit(id,
        new MedicalVisitRequest(LocalDate.now(), null, MedicalVisitResult.APTE, null, null)))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void deleteUnknownMedicalVisitIs404() {
    UUID id = UUID.randomUUID();
    when(medicalVisits.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.deleteMedicalVisit(id)).isInstanceOf(NotFoundException.class);
  }

  // --- trainings (happy path + not-found) ------------------------------------

  @Test
  void addTrainingPersistsAgainstTheAgent() {
    Agent a = agent();
    when(agents.findById(a.getId())).thenReturn(Optional.of(a));
    when(trainings.save(any())).thenAnswer(inv -> inv.getArgument(0));

    var response = service.addTraining(a.getId(),
        new TrainingRequest("Recyclage radar", "ENNA", LocalDate.of(2026, 2, 1), 8,
            TrainingOutcome.REUSSI, "CERT-9981"));

    assertThat(response.title()).isEqualTo("Recyclage radar");
    assertThat(response.outcome()).isEqualTo(TrainingOutcome.REUSSI);
  }

  @Test
  void deleteUnknownTrainingIs404() {
    UUID id = UUID.randomUUID();
    when(trainings.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.deleteTraining(id)).isInstanceOf(NotFoundException.class);
  }
}
