package com.navigation.documents.domain;

/**
 * Document validation-workflow state (SPEC §3.5 / §3.8 validation workflow, Phase 3B; {@link
 * #ARCHIVED} added for SPEC §8.6 "archivage").
 *
 * <p>Lifecycle: {@link #DRAFT} → {@link #SUBMITTED} → {@link #UNDER_REVIEW} → {@link #APPROVED} →
 * {@link #PUBLISHED}, with {@link #REJECTED} branching off review (back to the author) and a
 * return-to-{@link #DRAFT} path from {@code REJECTED} or {@code SUBMITTED}. Existing GED documents
 * migrated before 3B default to {@link #PUBLISHED} so they stay visible.
 *
 * <p>{@link #ARCHIVED} is a terminal retention state reachable from {@link #PUBLISHED} (normal
 * end-of-life) or {@link #REJECTED} (a stale, never-revised rejection the author never returned to
 * draft) — the only two states a document can be left in indefinitely with no further workflow
 * action pending. Archived documents are excluded from default search/listing (see
 * {@code DocumentRepository#search}) but remain viewable/downloadable on direct request; nothing is
 * ever hard-deleted by archival.
 */
public enum ValidationState {
  DRAFT,
  SUBMITTED,
  UNDER_REVIEW,
  APPROVED,
  REJECTED,
  PUBLISHED,
  ARCHIVED
}
