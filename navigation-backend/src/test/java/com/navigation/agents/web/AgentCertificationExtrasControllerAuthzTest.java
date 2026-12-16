package com.navigation.agents.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.agents.domain.MedicalVisitResult;
import com.navigation.agents.domain.TrainingOutcome;
import com.navigation.agents.service.AgentService;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Verifies the {@code @PreAuthorize} gates on the medical-visits, trainings, renewal-history and
 * attachment endpoints added to close the SPEC §8.5 traceability gaps — same AGENTS:READ/UPDATE
 * codes as the neighboring certification endpoints, read-only users must be denied on mutations.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AgentCertificationExtrasControllerAuthzTest.TestConfig.class)
class AgentCertificationExtrasControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    AgentService agentService() {
      return mock(AgentService.class);
    }

    @Bean
    AgentController agentController(AgentService agentService) {
      return new AgentController(agentService);
    }

    @Bean
    CertificationController certificationController(AgentService agentService) {
      return new CertificationController(agentService);
    }

    @Bean
    MedicalVisitController medicalVisitController(AgentService agentService) {
      return new MedicalVisitController(agentService);
    }

    @Bean
    TrainingController trainingController(AgentService agentService) {
      return new TrainingController(agentService);
    }
  }

  @Autowired private AgentController agentController;
  @Autowired private CertificationController certificationController;
  @Autowired private MedicalVisitController medicalVisitController;
  @Autowired private TrainingController trainingController;
  @Autowired private AgentService agentService;

  private final UUID agentId = UUID.randomUUID();
  private final UUID certId = UUID.randomUUID();

  private MedicalVisitRequest medicalVisitRequest() {
    return new MedicalVisitRequest(LocalDate.now(), "Dr Smail", MedicalVisitResult.APTE, null, null);
  }

  private TrainingRequest trainingRequest() {
    return new TrainingRequest("Recyclage radar", "ENNA", LocalDate.now(), 8, TrainingOutcome.REUSSI, null);
  }

  // --- authorization denied for read-only users ------------------------------

  @Test
  @WithMockUser(authorities = "AGENTS:READ")
  void addMedicalVisitDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> agentController.addMedicalVisit(agentId, medicalVisitRequest()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "AGENTS:READ")
  void addTrainingDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> agentController.addTraining(agentId, trainingRequest()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "AGENTS:READ")
  void deleteMedicalVisitDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> medicalVisitController.delete(UUID.randomUUID()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "AGENTS:READ")
  void deleteTrainingDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> trainingController.delete(UUID.randomUUID()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "AGENTS:READ")
  void uploadAttachmentDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> certificationController.uploadAttachment(certId, null))
        .isInstanceOf(AccessDeniedException.class);
  }

  // --- authorization allowed ---------------------------------------------------

  @Test
  @WithMockUser(authorities = "AGENTS:UPDATE")
  void addMedicalVisitAllowedForUpdater() {
    when(agentService.addMedicalVisit(agentId, medicalVisitRequest())).thenReturn(
        new MedicalVisitResponse(UUID.randomUUID(), LocalDate.now(), "Dr Smail",
            MedicalVisitResult.APTE, null, null));
    assertThat(agentController.addMedicalVisit(agentId, medicalVisitRequest()).examiner())
        .isEqualTo("Dr Smail");
  }

  @Test
  @WithMockUser(authorities = "AGENTS:READ")
  void listMedicalVisitsDeniedForSimpleReader() {
    // Données de santé (résultat, restrictions) : un contrôleur ou un agent de piste qui consulte
    // la liste des agents ne doit pas voir les visites médicales de ses collègues.
    assertThatThrownBy(() -> agentController.medicalVisits(agentId))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "AGENTS:UPDATE")
  void listMedicalVisitsAllowedForAgentManagement() {
    when(agentService.listMedicalVisits(agentId)).thenReturn(List.of());
    assertThat(agentController.medicalVisits(agentId)).isEmpty();
  }

  @Test
  @WithMockUser(authorities = "AGENTS:READ")
  void renewalsAllowedForReader() {
    when(agentService.renewals(certId)).thenReturn(List.of());
    assertThat(certificationController.renewals(certId)).isEmpty();
  }

  @Test
  @WithMockUser(authorities = "AGENTS:UPDATE")
  void uploadAttachmentAllowedForUpdater() {
    when(agentService.uploadAttachment(certId, null)).thenReturn(
        new CertificationResponse(certId, "MEDICAL", "Aptitude médicale", null, null, null,
            com.navigation.agents.domain.ExpiryStatus.NONE, null, true, "scan.pdf"));
    assertThat(certificationController.uploadAttachment(certId, null).hasAttachment()).isTrue();
  }
}
