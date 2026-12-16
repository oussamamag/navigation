package com.navigation.documents.web;

import com.navigation.documents.domain.ValidationAction;
import com.navigation.documents.service.DocumentValidationService;
import com.navigation.documents.web.DocumentValidationDtos.DelegationRequest;
import com.navigation.documents.web.DocumentValidationDtos.DelegationResponse;
import com.navigation.documents.web.DocumentValidationDtos.RejectRequest;
import com.navigation.documents.web.DocumentValidationDtos.TransitionRequest;
import com.navigation.documents.web.DocumentValidationDtos.ValidationStateResponse;
import com.navigation.documents.web.DocumentValidationDtos.ValidationStepResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Document validation workflow (SPEC §3.8, Phase 3B). Author actions (submit / return-to-draft)
 * require {@code DOCUMENTS:CREATE} or {@code DOCUMENTS:UPDATE}; review/approve/reject/publish require
 * {@code DOCUMENTS:VALIDATE} <em>or</em> an active delegation to the caller (evaluated server-side by
 * {@code docValidationAuthz}). Delegation management requires {@code DOCUMENTS:VALIDATE} — you may only
 * delegate authority you hold. Archiving (SPEC §8.6, PUBLISHED|REJECTED → ARCHIVED) uses the same gate
 * as the reviewer transitions. Every mutation is auto-audited and recorded as a history step.
 */
@Tag(name = "Document Validation")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class DocumentValidationController {

  private final DocumentValidationService service;

  // --- author transitions (CREATE / UPDATE) ---------------------------------

  @Operation(summary = "Submit a draft for validation (DRAFT → SUBMITTED)")
  @PostMapping("/documents/{id}/submit")
  @PreAuthorize("hasPermission('DOCUMENTS','CREATE') or hasPermission('DOCUMENTS','UPDATE')")
  public ValidationStateResponse submit(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) TransitionRequest request,
      Authentication auth) {
    return service.transition(id, ValidationAction.SUBMIT, comment(request), auth.getName());
  }

  @Operation(summary = "Return a submitted or rejected document to draft (→ DRAFT)")
  @PostMapping("/documents/{id}/return-to-draft")
  @PreAuthorize("hasPermission('DOCUMENTS','CREATE') or hasPermission('DOCUMENTS','UPDATE')")
  public ValidationStateResponse returnToDraft(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) TransitionRequest request,
      Authentication auth) {
    return service.transition(id, ValidationAction.RETURN, comment(request), auth.getName());
  }

  // --- reviewer transitions (VALIDATE or active delegation) -----------------

  @Operation(summary = "Start reviewing a submitted document (SUBMITTED → UNDER_REVIEW)")
  @PostMapping("/documents/{id}/start-review")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')"
      + " or @docValidationAuthz.canReview(#id, authentication)")
  public ValidationStateResponse startReview(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) TransitionRequest request,
      Authentication auth) {
    return service.transition(id, ValidationAction.START_REVIEW, comment(request), auth.getName());
  }

  @Operation(summary = "Approve a document under review (UNDER_REVIEW → APPROVED)")
  @PostMapping("/documents/{id}/approve")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')"
      + " or @docValidationAuthz.canReview(#id, authentication)")
  public ValidationStateResponse approve(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) TransitionRequest request,
      Authentication auth) {
    return service.transition(id, ValidationAction.APPROVE, comment(request), auth.getName());
  }

  @Operation(summary = "Reject a document under review — comment required (UNDER_REVIEW → REJECTED)")
  @PostMapping("/documents/{id}/reject")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')"
      + " or @docValidationAuthz.canReview(#id, authentication)")
  public ValidationStateResponse reject(
      @PathVariable UUID id,
      @Valid @RequestBody RejectRequest request,
      Authentication auth) {
    return service.transition(id, ValidationAction.REJECT, request.comment(), auth.getName());
  }

  @Operation(summary = "Publish an approved document (APPROVED → PUBLISHED)")
  @PostMapping("/documents/{id}/publish")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')"
      + " or @docValidationAuthz.canReview(#id, authentication)")
  public ValidationStateResponse publish(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) TransitionRequest request,
      Authentication auth) {
    return service.transition(id, ValidationAction.PUBLISH, comment(request), auth.getName());
  }

  @Operation(summary = "Archive a published or rejected document (PUBLISHED|REJECTED → ARCHIVED)")
  @PostMapping("/documents/{id}/archive")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')"
      + " or @docValidationAuthz.canReview(#id, authentication)")
  public ValidationStateResponse archive(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) TransitionRequest request,
      Authentication auth) {
    return service.transition(id, ValidationAction.ARCHIVE, comment(request), auth.getName());
  }

  // --- history --------------------------------------------------------------

  @Operation(summary = "Ordered validation history of a document")
  @GetMapping("/documents/{id}/validation-history")
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public List<ValidationStepResponse> history(@PathVariable UUID id) {
    return service.history(id);
  }

  // --- delegation -----------------------------------------------------------

  @Operation(summary = "Delegate validation authority for this document to another user")
  @PostMapping("/documents/{id}/delegations")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public DelegationResponse createDelegation(
      @PathVariable UUID id, @Valid @RequestBody DelegationRequest request, Authentication auth) {
    return service.createDelegation(id, request, auth.getName());
  }

  @Operation(summary = "List validation delegations for a document")
  @GetMapping("/documents/{id}/delegations")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')")
  public List<DelegationResponse> listDelegations(@PathVariable UUID id) {
    return service.listDelegations(id);
  }

  @Operation(summary = "Revoke a validation delegation")
  @DeleteMapping("/delegations/{delegationId}")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')")
  public DelegationResponse revokeDelegation(@PathVariable UUID delegationId) {
    return service.revokeDelegation(delegationId);
  }

  private static String comment(TransitionRequest request) {
    return request == null ? null : request.comment();
  }
}
