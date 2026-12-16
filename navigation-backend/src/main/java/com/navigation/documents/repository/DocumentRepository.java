package com.navigation.documents.repository;

import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.ValidationState;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

  /**
   * Document search (SPEC §8.6 "recherche avancée"): title/description substring match OR
   * full-text match against title + description + extracted content (the generated {@code
   * search_vector} column, GIN-indexed — see Liquibase 0028), plus the existing category/AIS-type/
   * validation-state filters and a created-date and/or published-date range.
   *
   * <p>Archived documents are excluded by default: pass an explicit {@code validationState} of
   * {@code ARCHIVED} to fetch them, or set {@code includeArchived} to include them alongside
   * everything else. Nothing here ever deletes a row — archival only changes visibility.
   *
   * <p>Native query: {@code to_tsvector}/{@code websearch_to_tsquery} and the correlated
   * "published between" check (via {@code document_approval_steps}) have no clean JPQL
   * equivalent. Enum/empty-string params follow the same "never bind a null into text ops"
   * convention as the rest of this class — callers (DocumentServiceImpl) pass {@code ""} for an
   * absent string filter and {@code null} for an absent date/enum filter.
   */
  @Query(value = """
      select distinct d.* from documents d
      join document_categories c on c.id = d.category_id
      where (:q = '' or d.search_vector @@ websearch_to_tsquery('french', :q)
             or lower(d.title) like lower(concat('%', :q, '%')))
        and (:category = '' or c.code = :category)
        and (:aisType = '' or d.ais_type = :aisType)
        and (
              (:validationState <> '' and d.validation_state = :validationState)
              or (:validationState = '' and (:includeArchived = true or d.validation_state <> 'ARCHIVED'))
            )
        and (:createdFrom is null or d.created_at >= :createdFrom)
        and (:createdTo is null or d.created_at < (:createdTo + 1))
        and (:publishedFrom is null or exists (
              select 1 from document_approval_steps s
              where s.document_id = d.id and s.to_state = 'PUBLISHED' and s.decided_at >= :publishedFrom))
        and (:publishedTo is null or exists (
              select 1 from document_approval_steps s
              where s.document_id = d.id and s.to_state = 'PUBLISHED' and s.decided_at < (:publishedTo + 1)))
      order by d.title asc
      """, nativeQuery = true)
  List<Document> search(
      @Param("q") String q,
      @Param("category") String category,
      @Param("aisType") String aisType,
      @Param("validationState") String validationState,
      @Param("includeArchived") boolean includeArchived,
      @Param("createdFrom") LocalDate createdFrom,
      @Param("createdTo") LocalDate createdTo,
      @Param("publishedFrom") LocalDate publishedFrom,
      @Param("publishedTo") LocalDate publishedTo);

  List<Document> findByIdInOrderByEffectiveDateDescUpdatedAtDesc(List<UUID> ids);

  /**
   * AIS documents (typed, not {@link com.navigation.documents.domain.AisType#OTHER}) with an expiry
   * date at or before the given cut-off — the candidates for expiry alerts.
   */
  @Query("""
      select d from Document d
      where d.aisType <> com.navigation.documents.domain.AisType.OTHER
        and d.expiryDate is not null
        and d.expiryDate <= :cutoff
      order by d.expiryDate asc
      """)
  List<Document> findAisExpiringOnOrBefore(@Param("cutoff") LocalDate cutoff);

  /** Typed AIS documents that carry a revision label — candidates for revision-available signals. */
  @Query("""
      select d from Document d
      where d.aisType <> com.navigation.documents.domain.AisType.OTHER
        and d.revision is not null and d.revision <> ''
      """)
  List<Document> findAisWithRevision();

  /**
   * Published or rejected documents whose last change ({@link
   * com.navigation.common.domain.AuditableEntity#getUpdatedAt()}, the closest available proxy for
   * "time since this document settled into its current state" — there is no dedicated
   * {@code publishedAt}/{@code archivedEligibleAt} column) is at or before {@code cutoff} —
   * candidates for the document-retention alert (SPEC §8.6 "archivage"). Already-archived
   * documents are naturally excluded since {@code ARCHIVED} isn't in the state list.
   */
  @Query("""
      select d from Document d
      where d.validationState in (
              com.navigation.documents.domain.ValidationState.PUBLISHED,
              com.navigation.documents.domain.ValidationState.REJECTED)
        and d.updatedAt <= :cutoff
      order by d.updatedAt asc
      """)
  List<Document> findRetentionCandidates(@Param("cutoff") Instant cutoff);

  /**
   * Identifiants des documents publiés : les seuls que l'assistant IA a le droit de citer
   * (cahier des charges §16.2 « filtrage par droits d'accès »). Un brouillon, un document en
   * revue, rejeté ou archivé n'est pas une procédure validée.
   */
  @Query("""
      select d.id from Document d
      where d.validationState = com.navigation.documents.domain.ValidationState.PUBLISHED
      """)
  List<UUID> findPublishedIds();
}
