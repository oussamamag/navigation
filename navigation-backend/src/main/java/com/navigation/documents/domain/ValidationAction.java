package com.navigation.documents.domain;

/**
 * A transition applied to a document's {@link ValidationState} (SPEC §3.8 validation workflow).
 * Each action is only legal from specific source states — see
 * {@code DocumentValidationServiceImpl#nextState}.
 */
public enum ValidationAction {
  /** Author sends a DRAFT for validation → SUBMITTED. */
  SUBMIT,
  /** Reviewer takes a SUBMITTED document into review → UNDER_REVIEW. */
  START_REVIEW,
  /** Reviewer approves a document UNDER_REVIEW → APPROVED. */
  APPROVE,
  /** Reviewer rejects a document UNDER_REVIEW (comment required) → REJECTED. */
  REJECT,
  /** An APPROVED document is published → PUBLISHED. */
  PUBLISH,
  /** Author returns a SUBMITTED or REJECTED document to DRAFT for revision. */
  RETURN,
  /** A PUBLISHED or REJECTED document past its retention window is archived → ARCHIVED. */
  ARCHIVE
}
