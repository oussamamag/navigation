package com.navigation.documents.service;

import com.navigation.documents.domain.ValidationAction;
import com.navigation.documents.web.DocumentValidationDtos.DelegationRequest;
import com.navigation.documents.web.DocumentValidationDtos.DelegationResponse;
import com.navigation.documents.web.DocumentValidationDtos.ValidationStateResponse;
import com.navigation.documents.web.DocumentValidationDtos.ValidationStepResponse;
import java.util.List;
import java.util.UUID;

/** Document validation workflow: state machine, approval history and delegation (SPEC §3.8). */
public interface DocumentValidationService {

  /**
   * Apply a workflow {@code action} to a document, recording a history step. Illegal transitions
   * raise a {@code ConflictException} (409); a blank comment on REJECT raises a validation error.
   */
  ValidationStateResponse transition(UUID documentId, ValidationAction action, String comment,
      String actor);

  /** Ordered validation history (oldest first) for a document. */
  List<ValidationStepResponse> history(UUID documentId);

  /** Delegate the caller's validation authority for a document (or globally) to another user. */
  DelegationResponse createDelegation(UUID documentId, DelegationRequest request, String delegator);

  /** Delegations recorded for a document (excludes global ones). */
  List<DelegationResponse> listDelegations(UUID documentId);

  /** Revoke a delegation (idempotent); a revoked delegation is never active. */
  DelegationResponse revokeDelegation(UUID delegationId);
}
