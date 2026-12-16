package com.navigation.documents.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.common.exception.ConflictException;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.DocumentApprovalStep;
import com.navigation.documents.domain.ValidationAction;
import com.navigation.documents.domain.ValidationDelegation;
import com.navigation.documents.domain.ValidationState;
import com.navigation.documents.repository.DocumentApprovalStepRepository;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.repository.ValidationDelegationRepository;
import com.navigation.documents.web.DocumentValidationDtos.DelegationRequest;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class DocumentValidationServiceImplTest {

  @Mock private DocumentRepository documents;
  @Mock private DocumentApprovalStepRepository steps;
  @Mock private ValidationDelegationRepository delegations;
  @Mock private ApplicationEventPublisher events;
  @InjectMocks private DocumentValidationServiceImpl service;

  private final UUID docId = UUID.randomUUID();

  private Document documentInState(ValidationState state) {
    Document d = new Document();
    d.setId(docId);
    d.setTitle("AIP GEN 1.1");
    d.setValidationState(state);
    return d;
  }

  private void stubSave() {
    when(steps.save(any(DocumentApprovalStep.class))).thenAnswer(inv -> {
      DocumentApprovalStep s = inv.getArgument(0);
      s.setId(UUID.randomUUID());
      return s;
    });
  }

  // --- happy path -----------------------------------------------------------

  @Test
  void submitMovesDraftToSubmittedAndRecordsStep() {
    when(documents.findById(docId)).thenReturn(Optional.of(documentInState(ValidationState.DRAFT)));
    stubSave();

    var result = service.transition(docId, ValidationAction.SUBMIT, null, "author");

    assertThat(result.state()).isEqualTo(ValidationState.SUBMITTED);
    assertThat(result.step().fromState()).isEqualTo(ValidationState.DRAFT);
    assertThat(result.step().toState()).isEqualTo(ValidationState.SUBMITTED);
    assertThat(result.step().actor()).isEqualTo("author");
    verify(steps).save(any(DocumentApprovalStep.class));
  }

  @Test
  void fullHappyPathDraftToPublished() {
    Document doc = documentInState(ValidationState.DRAFT);
    when(documents.findById(docId)).thenReturn(Optional.of(doc));
    stubSave();

    assertThat(service.transition(docId, ValidationAction.SUBMIT, null, "author").state())
        .isEqualTo(ValidationState.SUBMITTED);
    assertThat(service.transition(docId, ValidationAction.START_REVIEW, null, "ais").state())
        .isEqualTo(ValidationState.UNDER_REVIEW);
    assertThat(service.transition(docId, ValidationAction.APPROVE, "ok", "ais").state())
        .isEqualTo(ValidationState.APPROVED);
    assertThat(service.transition(docId, ValidationAction.PUBLISH, null, "ais").state())
        .isEqualTo(ValidationState.PUBLISHED);
    assertThat(doc.getValidationState()).isEqualTo(ValidationState.PUBLISHED);
  }

  @Test
  void rejectReturnsToRejectedThenReturnGoesBackToDraft() {
    Document doc = documentInState(ValidationState.UNDER_REVIEW);
    when(documents.findById(docId)).thenReturn(Optional.of(doc));
    stubSave();

    assertThat(service.transition(docId, ValidationAction.REJECT, "missing annex", "ais").state())
        .isEqualTo(ValidationState.REJECTED);
    assertThat(service.transition(docId, ValidationAction.RETURN, null, "author").state())
        .isEqualTo(ValidationState.DRAFT);
  }

  @Test
  void archiveMovesPublishedToArchived() {
    Document doc = documentInState(ValidationState.PUBLISHED);
    when(documents.findById(docId)).thenReturn(Optional.of(doc));
    stubSave();

    var result = service.transition(docId, ValidationAction.ARCHIVE, null, "ais");

    assertThat(result.state()).isEqualTo(ValidationState.ARCHIVED);
    assertThat(doc.getValidationState()).isEqualTo(ValidationState.ARCHIVED);
  }

  @Test
  void archiveMovesRejectedToArchived() {
    Document doc = documentInState(ValidationState.REJECTED);
    when(documents.findById(docId)).thenReturn(Optional.of(doc));
    stubSave();

    assertThat(service.transition(docId, ValidationAction.ARCHIVE, null, "ais").state())
        .isEqualTo(ValidationState.ARCHIVED);
  }

  // --- illegal transition (409 conflict) ------------------------------------

  @Test
  void approveFromDraftIsIllegal() {
    when(documents.findById(docId)).thenReturn(Optional.of(documentInState(ValidationState.DRAFT)));

    assertThatThrownBy(() -> service.transition(docId, ValidationAction.APPROVE, "x", "ais"))
        .isInstanceOf(ConflictException.class);
    verify(steps, never()).save(any());
  }

  @Test
  void publishFromSubmittedIsIllegal() {
    when(documents.findById(docId))
        .thenReturn(Optional.of(documentInState(ValidationState.SUBMITTED)));

    assertThatThrownBy(() -> service.transition(docId, ValidationAction.PUBLISH, null, "ais"))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void archiveFromDraftIsIllegal() {
    // Only PUBLISHED and REJECTED are archivable — a document still mid-workflow must not be
    // archived out from under its author/reviewer.
    when(documents.findById(docId)).thenReturn(Optional.of(documentInState(ValidationState.DRAFT)));

    assertThatThrownBy(() -> service.transition(docId, ValidationAction.ARCHIVE, null, "ais"))
        .isInstanceOf(ConflictException.class);
    verify(steps, never()).save(any());
  }

  @Test
  void archiveFromApprovedIsIllegal() {
    when(documents.findById(docId))
        .thenReturn(Optional.of(documentInState(ValidationState.APPROVED)));

    assertThatThrownBy(() -> service.transition(docId, ValidationAction.ARCHIVE, null, "ais"))
        .isInstanceOf(ConflictException.class);
  }

  // --- validation failure ---------------------------------------------------

  @Test
  void rejectRequiresComment() {
    // Comment validated before the document is loaded, so no repository stubbing needed.
    assertThatThrownBy(() -> service.transition(docId, ValidationAction.REJECT, "   ", "ais"))
        .isInstanceOf(IllegalArgumentException.class);
    verify(steps, never()).save(any());
  }

  // --- delegation -----------------------------------------------------------

  @Test
  void createDelegationPersistsActiveWindow() {
    when(documents.findById(docId)).thenReturn(Optional.of(documentInState(ValidationState.DRAFT)));
    when(delegations.save(any(ValidationDelegation.class))).thenAnswer(inv -> {
      ValidationDelegation d = inv.getArgument(0);
      d.setId(UUID.randomUUID());
      return d;
    });

    var request = new DelegationRequest(
        "reviewer2", LocalDate.now().minusDays(1), LocalDate.now().plusDays(5), "vacances");
    var response = service.createDelegation(docId, request, "ais");

    assertThat(response.delegator()).isEqualTo("ais");
    assertThat(response.delegate()).isEqualTo("reviewer2");
    assertThat(response.active()).isTrue();
  }

  @Test
  void createDelegationRejectsSelfDelegation() {
    when(documents.findById(docId)).thenReturn(Optional.of(documentInState(ValidationState.DRAFT)));

    var request = new DelegationRequest("ais", LocalDate.now(), null, null);

    assertThatThrownBy(() -> service.createDelegation(docId, request, "ais"))
        .isInstanceOf(ConflictException.class);
    verify(delegations, never()).save(any());
  }
}
