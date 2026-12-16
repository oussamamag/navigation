package com.navigation.documents.web;

import com.navigation.documents.domain.ValidationAction;
import com.navigation.documents.domain.ValidationState;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Request/response DTOs for the document validation workflow (SPEC §3.8, Phase 3B). */
public final class DocumentValidationDtos {

  private DocumentValidationDtos() {}

  /** Optional justification carried by a transition. Mandatory on REJECT (checked in the service). */
  public record TransitionRequest(@Size(max = 1000) String comment) {}

  /** Reject a document under review — comment is required. */
  public record RejectRequest(@NotBlank @Size(max = 1000) String comment) {}

  /** One recorded validation step (history row). */
  public record ValidationStepResponse(
      UUID id,
      UUID documentId,
      ValidationState fromState,
      ValidationState toState,
      ValidationAction action,
      String actor,
      Instant decidedAt,
      String comment) {}

  /** Result of a transition: the document's new state plus the step that was recorded. */
  public record ValidationStateResponse(
      UUID documentId,
      ValidationState state,
      ValidationStepResponse step) {}

  /** Create a delegation of validation authority to another user. */
  public record DelegationRequest(
      @NotBlank @Size(max = 64) String delegateLogin,
      @NotNull LocalDate fromDate,
      LocalDate toDate,
      @Size(max = 500) String note) {}

  public record DelegationResponse(
      UUID id,
      UUID documentId,
      String delegator,
      String delegate,
      LocalDate fromDate,
      LocalDate toDate,
      Instant revokedAt,
      String note,
      boolean active) {}
}
