package com.navigation.documents.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.documents.domain.ValidationState;
import com.navigation.documents.repository.ValidationDelegationRepository;
import com.navigation.documents.service.DocumentValidationService;
import com.navigation.documents.web.DocumentValidationDtos.TransitionRequest;
import com.navigation.documents.web.DocumentValidationDtos.ValidationStateResponse;
import com.navigation.security.rbac.DocValidationAuthorizer;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Verifies the {@code @PreAuthorize} gates on {@link DocumentValidationController} with the real
 * {@link NavigationPermissionEvaluator} and {@link DocValidationAuthorizer} — no web/DB context. Confirms
 * SPEC §8: author transitions need DOCUMENTS:CREATE|UPDATE, review/approve need DOCUMENTS:VALIDATE or
 * an active delegation, and read-only users are denied.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = DocumentValidationControllerAuthzTest.TestConfig.class)
class DocumentValidationControllerAuthzTest {

  @Configuration
  @org.springframework.context.annotation.Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    ValidationDelegationRepository validationDelegationRepository() {
      return mock(ValidationDelegationRepository.class);
    }

    @Bean("docValidationAuthz")
    DocValidationAuthorizer docValidationAuthz(ValidationDelegationRepository repo) {
      return new DocValidationAuthorizer(repo);
    }

    @Bean
    DocumentValidationService documentValidationService() {
      return mock(DocumentValidationService.class);
    }

    @Bean
    DocumentValidationController documentValidationController(DocumentValidationService service) {
      return new DocumentValidationController(service);
    }
  }

  @Autowired private DocumentValidationController controller;
  @Autowired private DocumentValidationService service;
  @Autowired private ValidationDelegationRepository delegations;

  private final UUID docId = UUID.randomUUID();

  private ValidationStateResponse ok() {
    return new ValidationStateResponse(docId, ValidationState.APPROVED, null);
  }

  // --- authorization denied -------------------------------------------------

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void approveDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> controller.approve(docId, new TransitionRequest(null), auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void submitDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> controller.submit(docId, new TransitionRequest(null), auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void createDelegationDeniedForNonValidator() {
    assertThatThrownBy(() -> controller.listDelegations(docId))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void archiveDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> controller.archive(docId, new TransitionRequest(null), auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = {"DOCUMENTS:CREATE", "DOCUMENTS:UPDATE"})
  void archiveDeniedForAuthorWithoutValidate() {
    // Archiving is a reviewer/retention action, not an author one — holding CREATE/UPDATE (which
    // is enough to submit/return-to-draft) must not be enough to archive.
    assertThatThrownBy(() -> controller.archive(docId, new TransitionRequest(null), auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  // --- authorization allowed ------------------------------------------------

  @Test
  @WithMockUser(authorities = "DOCUMENTS:VALIDATE")
  void approveAllowedForValidator() {
    when(service.transition(eq(docId), any(), any(), any())).thenReturn(ok());
    assertThat(controller.approve(docId, new TransitionRequest(null), auth()).state())
        .isEqualTo(ValidationState.APPROVED);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:VALIDATE")
  void archiveAllowedForValidator() {
    when(service.transition(eq(docId), any(), any(), any()))
        .thenReturn(new ValidationStateResponse(docId, ValidationState.ARCHIVED, null));
    assertThat(controller.archive(docId, new TransitionRequest(null), auth()).state())
        .isEqualTo(ValidationState.ARCHIVED);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:CREATE")
  void submitAllowedForAuthor() {
    when(service.transition(eq(docId), any(), any(), any())).thenReturn(ok());
    assertThat(controller.submit(docId, new TransitionRequest(null), auth())).isNotNull();
  }

  @Test
  @WithMockUser(username = "delegate", authorities = "DOCUMENTS:READ")
  void approveAllowedViaActiveDelegation() {
    // Read-only user with no VALIDATE, but an active delegation to them covers the document.
    when(delegations.hasActiveDelegation(eq(docId), eq("delegate"), any(LocalDate.class)))
        .thenReturn(true);
    when(service.transition(eq(docId), any(), any(), any())).thenReturn(ok());
    assertThat(controller.approve(docId, new TransitionRequest(null), auth()).state())
        .isEqualTo(ValidationState.APPROVED);
  }

  private static Authentication auth() {
    return SecurityContextHolder.getContext().getAuthentication();
  }
}
