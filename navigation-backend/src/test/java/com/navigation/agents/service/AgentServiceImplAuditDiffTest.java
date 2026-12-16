package com.navigation.agents.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.navigation.agents.domain.Agent;
import com.navigation.agents.domain.OrgService;
import com.navigation.agents.repository.AgentRepository;
import com.navigation.agents.repository.CertificationRenewalRepository;
import com.navigation.agents.repository.CertificationRepository;
import com.navigation.agents.repository.CertificationTypeRepository;
import com.navigation.agents.repository.MedicalVisitRepository;
import com.navigation.agents.repository.OrgServiceRepository;
import com.navigation.agents.repository.TrainingRepository;
import com.navigation.agents.web.AgentRequest;
import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.audit.service.FieldChange;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.storage.DocumentStorage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Agent updates have no dedicated history mechanism (unlike certification date changes, which go
 * through {@link CertificationRenewal}), so they are one of the entities wired up to the generic
 * before/after diff capture (SPEC §9.4). Verifies the diff is computed correctly (happy path),
 * excludes unchanged fields, and that a failed update stages nothing.
 */
@ExtendWith(MockitoExtension.class)
class AgentServiceImplAuditDiffTest {

  @Mock private AgentRepository agents;
  @Mock private CertificationRepository certifications;
  @Mock private OrgServiceRepository services;
  @Mock private CertificationTypeRepository types;
  @Mock private CertificationRenewalRepository renewals;
  @Mock private MedicalVisitRepository medicalVisits;
  @Mock private TrainingRepository trainings;
  @Mock private DocumentStorage storage;

  private AuditChangeTracker changeTracker;
  private AgentServiceImpl service;

  @BeforeEach
  void setUp() {
    changeTracker = new AuditChangeTracker();
    service = new AgentServiceImpl(
        agents, certifications, services, types, renewals, medicalVisits, trainings, storage,
        changeTracker);
  }

  private static Agent agent() {
    Agent a = new Agent();
    a.setId(UUID.randomUUID());
    a.setMatricule("AG001");
    a.setFirstName("Yacine");
    a.setLastName("Kaci");
    a.setJobFunction("Contrôleur");
    a.setGrade("Grade 2");
    a.setEmail("yacine.kaci@navigation.dz");
    a.setActive(true);
    return a;
  }

  @Test
  void updatingAgentStagesOnlyTheChangedFields() {
    Agent a = agent();
    when(agents.findById(a.getId())).thenReturn(Optional.of(a));
    lenient().when(agents.save(any())).thenAnswer(inv -> inv.getArgument(0));

    service.update(a.getId(), new AgentRequest(
        "AG001", "Yacine", "Kaci", "Superviseur", "Grade 2", "yacine.kaci@navigation.dz",
        true, null));

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).hasSize(1);
    assertThat(staged.get(0).field()).isEqualTo("jobFunction");
    assertThat(staged.get(0).oldValue()).isEqualTo("Contrôleur");
    assertThat(staged.get(0).newValue()).isEqualTo("Superviseur");
  }

  @Test
  void updatingAgentWithIdenticalValuesStagesNothing() {
    Agent a = agent();
    when(agents.findById(a.getId())).thenReturn(Optional.of(a));
    lenient().when(agents.save(any())).thenAnswer(inv -> inv.getArgument(0));

    service.update(a.getId(), new AgentRequest(
        "AG001", "Yacine", "Kaci", "Contrôleur", "Grade 2", "yacine.kaci@navigation.dz",
        true, null));

    assertThat(changeTracker.drainAndClear()).isEmpty();
  }

  @Test
  void updatingAnUnknownAgentStagesNothingAndFails() {
    UUID id = UUID.randomUUID();
    when(agents.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.update(id, new AgentRequest(
        "AG002", "X", "Y", null, null, null, true, null)))
        .isInstanceOf(NotFoundException.class);

    assertThat(changeTracker.drainAndClear()).isEmpty();
  }

  @Test
  void serviceCodeChangeIsDiffedByCode() {
    Agent a = agent();
    OrgService svc = new OrgService();
    svc.setCode("ATC");
    svc.setName("Contrôle aérien");
    when(agents.findById(a.getId())).thenReturn(Optional.of(a));
    when(services.findByCode("ATC")).thenReturn(Optional.of(svc));
    lenient().when(agents.save(any())).thenAnswer(inv -> inv.getArgument(0));

    service.update(a.getId(), new AgentRequest(
        "AG001", "Yacine", "Kaci", "Contrôleur", "Grade 2", "yacine.kaci@navigation.dz",
        true, "ATC"));

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).extracting("field").contains("serviceCode");
    assertThat(staged.stream().filter(c -> c.field().equals("serviceCode")).findFirst().get()
        .newValue()).isEqualTo("ATC");
  }
}
