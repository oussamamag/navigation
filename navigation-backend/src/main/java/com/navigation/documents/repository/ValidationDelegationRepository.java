package com.navigation.documents.repository;

import com.navigation.documents.domain.ValidationDelegation;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ValidationDelegationRepository
    extends JpaRepository<ValidationDelegation, UUID> {

  /** Delegations scoped to a document (newest first) — excludes global ones. */
  List<ValidationDelegation> findByDocumentIdOrderByCreatedAtDesc(UUID documentId);

  /**
   * True when {@code login} holds an active delegation covering the given document — either a
   * per-document delegation for it or a global delegation — that is not revoked and whose date
   * window includes {@code today}. Backs the {@code @PreAuthorize} check for review/approve actions.
   */
  @Query("""
      select count(d) > 0 from ValidationDelegation d
      where d.delegate = :login
        and d.revokedAt is null
        and (d.documentId is null or d.documentId = :documentId)
        and d.fromDate <= :today
        and (d.toDate is null or d.toDate >= :today)
      """)
  boolean hasActiveDelegation(
      @Param("documentId") UUID documentId,
      @Param("login") String login,
      @Param("today") LocalDate today);
}
