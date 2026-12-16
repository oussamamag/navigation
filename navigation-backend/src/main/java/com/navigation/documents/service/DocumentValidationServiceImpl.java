package com.navigation.documents.service;

import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.DocumentApprovalStep;
import com.navigation.documents.domain.ValidationAction;
import com.navigation.documents.domain.ValidationDelegation;
import com.navigation.documents.domain.ValidationState;
import com.navigation.documents.event.DocumentChangedEvent;
import com.navigation.documents.repository.DocumentApprovalStepRepository;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.repository.ValidationDelegationRepository;
import com.navigation.documents.web.DocumentValidationDtos.DelegationRequest;
import com.navigation.documents.web.DocumentValidationDtos.DelegationResponse;
import com.navigation.documents.web.DocumentValidationDtos.ValidationStateResponse;
import com.navigation.documents.web.DocumentValidationDtos.ValidationStepResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DocumentValidationServiceImpl implements DocumentValidationService {

  private final DocumentRepository documents;
  private final DocumentApprovalStepRepository steps;
  private final ValidationDelegationRepository delegations;
  private final ApplicationEventPublisher events;

  /**
   * Legal transitions: {@code action -> (from -> to)}. Anything absent is illegal and rejected with
   * a {@link ConflictException}. RETURN accepts two sources (author retracts a SUBMITTED doc, or
   * revises a REJECTED one) — handled explicitly in {@link #nextState}.
   */
  private static final Map<ValidationAction, Map<ValidationState, ValidationState>> TRANSITIONS =
      Map.of(
          ValidationAction.SUBMIT,
          Map.of(ValidationState.DRAFT, ValidationState.SUBMITTED),
          ValidationAction.START_REVIEW,
          Map.of(ValidationState.SUBMITTED, ValidationState.UNDER_REVIEW),
          ValidationAction.APPROVE,
          Map.of(ValidationState.UNDER_REVIEW, ValidationState.APPROVED),
          ValidationAction.REJECT,
          Map.of(ValidationState.UNDER_REVIEW, ValidationState.REJECTED),
          ValidationAction.PUBLISH,
          Map.of(ValidationState.APPROVED, ValidationState.PUBLISHED),
          ValidationAction.RETURN,
          Map.of(
              ValidationState.SUBMITTED, ValidationState.DRAFT,
              ValidationState.REJECTED, ValidationState.DRAFT),
          // Retention archival (SPEC §8.6): only from the two states that have no further workflow
          // action pending — a published document, or a rejection the author never revised.
          ValidationAction.ARCHIVE,
          Map.of(
              ValidationState.PUBLISHED, ValidationState.ARCHIVED,
              ValidationState.REJECTED, ValidationState.ARCHIVED));

  @Override
  @Transactional
  public ValidationStateResponse transition(
      UUID documentId, ValidationAction action, String comment, String actor) {
    if (action == ValidationAction.REJECT && (comment == null || comment.isBlank())) {
      throw new IllegalArgumentException("A comment is required to reject a document");
    }
    Document doc = requireDoc(documentId);
    ValidationState from = doc.getValidationState();
    ValidationState to = nextState(from, action);

    doc.setValidationState(to);
    documents.save(doc);

    DocumentApprovalStep step = new DocumentApprovalStep();
    step.setDocument(doc);
    step.setFromState(from);
    step.setToState(to);
    step.setAction(action);
    step.setActor(actor);
    step.setDecidedAt(Instant.now());
    step.setComment(comment == null || comment.isBlank() ? null : comment.trim());
    DocumentApprovalStep saved = steps.save(step);

    events.publishEvent(DocumentChangedEvent.upsert(doc.getId()));
    return new ValidationStateResponse(doc.getId(), to, toStepResponse(saved));
  }

  @Override
  @Transactional(readOnly = true)
  public List<ValidationStepResponse> history(UUID documentId) {
    requireDoc(documentId);
    return steps.findByDocumentIdOrderByDecidedAtAsc(documentId).stream()
        .map(DocumentValidationServiceImpl::toStepResponse).toList();
  }

  @Override
  @Transactional
  public DelegationResponse createDelegation(
      UUID documentId, DelegationRequest request, String delegator) {
    requireDoc(documentId);
    String delegate = request.delegateLogin() == null ? "" : request.delegateLogin().trim();
    if (delegate.isEmpty()) {
      throw new IllegalArgumentException("delegateLogin must not be blank");
    }
    if (delegate.equalsIgnoreCase(delegator)) {
      throw new ConflictException("A user cannot delegate to themselves");
    }
    if (request.toDate() != null && request.toDate().isBefore(request.fromDate())) {
      throw new IllegalArgumentException("toDate must not precede fromDate");
    }
    ValidationDelegation d = new ValidationDelegation();
    d.setDocumentId(documentId);
    d.setDelegator(delegator);
    d.setDelegate(delegate);
    d.setFromDate(request.fromDate());
    d.setToDate(request.toDate());
    d.setNote(request.note());
    return toDelegationResponse(delegations.save(d));
  }

  @Override
  @Transactional(readOnly = true)
  public List<DelegationResponse> listDelegations(UUID documentId) {
    requireDoc(documentId);
    return delegations.findByDocumentIdOrderByCreatedAtDesc(documentId).stream()
        .map(DocumentValidationServiceImpl::toDelegationResponse).toList();
  }

  @Override
  @Transactional
  public DelegationResponse revokeDelegation(UUID delegationId) {
    ValidationDelegation d = delegations.findById(delegationId)
        .orElseThrow(() -> new NotFoundException("Delegation not found: " + delegationId));
    if (d.getRevokedAt() == null) {
      d.setRevokedAt(Instant.now());
      d = delegations.save(d);
    }
    return toDelegationResponse(d);
  }

  // --- state machine --------------------------------------------------------

  /** Resolve the target state for {@code action} from {@code from}, or reject the transition. */
  private static ValidationState nextState(ValidationState from, ValidationAction action) {
    ValidationState to = TRANSITIONS.getOrDefault(action, Map.of()).get(from);
    if (to == null) {
      throw new ConflictException(
          "Illegal transition: cannot " + action + " a document in state " + from);
    }
    return to;
  }

  // --- helpers --------------------------------------------------------------

  private Document requireDoc(UUID id) {
    return documents.findById(id)
        .orElseThrow(() -> new NotFoundException("Document not found: " + id));
  }

  private static ValidationStepResponse toStepResponse(DocumentApprovalStep s) {
    return new ValidationStepResponse(
        s.getId(), s.getDocument().getId(), s.getFromState(), s.getToState(),
        s.getAction(), s.getActor(), s.getDecidedAt(), s.getComment());
  }

  private static DelegationResponse toDelegationResponse(ValidationDelegation d) {
    LocalDate today = LocalDate.now();
    boolean active = d.getRevokedAt() == null
        && !d.getFromDate().isAfter(today)
        && (d.getToDate() == null || !d.getToDate().isBefore(today));
    return new DelegationResponse(
        d.getId(), d.getDocumentId(), d.getDelegator(), d.getDelegate(),
        d.getFromDate(), d.getToDate(), d.getRevokedAt(), d.getNote(), active);
  }
}
