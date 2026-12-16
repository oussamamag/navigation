package com.navigation.documents.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.ValidationState;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.repository.ValidationDelegationRepository;
import com.navigation.documents.service.DocumentService;
import com.navigation.documents.web.DocumentDtos.DocumentDetailResponse;
import com.navigation.security.rbac.DocumentVisibility;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Un document non publié (brouillon, en revue, rejeté…) n'est visible que par ceux qui produisent
 * ou valident les documents, ou par le titulaire d'une délégation ; un simple lecteur ne voit que
 * les documents publiés — même règle que l'assistant IA. Vérifié avec les vrais
 * {@link NavigationPermissionEvaluator} et {@link DocumentVisibility}, sans contexte web ni base.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = DocumentControllerVisibilityTest.TestConfig.class)
class DocumentControllerVisibilityTest {

  @Configuration
  @org.springframework.context.annotation.Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    DocumentRepository documentRepository() {
      return mock(DocumentRepository.class);
    }

    @Bean
    ValidationDelegationRepository validationDelegationRepository() {
      return mock(ValidationDelegationRepository.class);
    }

    @Bean("docVisibility")
    DocumentVisibility docVisibility(DocumentRepository docs, ValidationDelegationRepository dels) {
      return new DocumentVisibility(docs, dels);
    }

    @Bean
    DocumentService documentService() {
      return mock(DocumentService.class);
    }

    @Bean
    DocumentController documentController(DocumentService service) {
      return new DocumentController(service);
    }
  }

  @Autowired private DocumentController controller;
  @Autowired private DocumentService service;
  @Autowired private DocumentRepository documents;
  @Autowired private ValidationDelegationRepository delegations;

  private final UUID docId = UUID.randomUUID();

  @BeforeEach
  void resetMocks() {
    reset(service, documents, delegations);
  }

  private void documentIn(ValidationState state) {
    Document d = new Document();
    d.setValidationState(state);
    when(documents.findById(docId)).thenReturn(Optional.of(d));
    when(service.get(docId)).thenReturn(mock(DocumentDetailResponse.class));
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void readerSeesPublishedDocument() {
    documentIn(ValidationState.PUBLISHED);
    assertThat(controller.get(docId)).isNotNull();
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void readerCannotOpenDraft() {
    documentIn(ValidationState.DRAFT);
    assertThatThrownBy(() -> controller.get(docId)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void readerCannotDownloadDocumentUnderReview() {
    documentIn(ValidationState.UNDER_REVIEW);
    assertThatThrownBy(() -> controller.download(docId, null))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = {"DOCUMENTS:READ", "DOCUMENTS:CREATE"})
  void authorSeesDraft() {
    documentIn(ValidationState.DRAFT);
    assertThat(controller.get(docId)).isNotNull();
  }

  @Test
  @WithMockUser(authorities = {"DOCUMENTS:READ", "DOCUMENTS:VALIDATE"})
  void validatorSeesRejectedDocument() {
    documentIn(ValidationState.REJECTED);
    assertThat(controller.get(docId)).isNotNull();
  }

  @Test
  @WithMockUser(username = "delegate", authorities = "DOCUMENTS:READ")
  void delegatedReviewerSeesDocumentUnderReview() {
    documentIn(ValidationState.UNDER_REVIEW);
    when(delegations.hasActiveDelegation(eq(docId), eq("delegate"), any(LocalDate.class)))
        .thenReturn(true);
    assertThat(controller.get(docId)).isNotNull();
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:CREATE")
  void creatorWithoutReadIsStillDenied() {
    // La règle de visibilité s'ajoute au droit de lecture, elle ne le remplace pas.
    documentIn(ValidationState.PUBLISHED);
    assertThatThrownBy(() -> controller.get(docId)).isInstanceOf(AccessDeniedException.class);
  }
}
