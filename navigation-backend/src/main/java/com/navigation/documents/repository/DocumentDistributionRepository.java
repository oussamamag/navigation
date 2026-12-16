package com.navigation.documents.repository;

import com.navigation.documents.domain.DocumentDistribution;
import com.navigation.documents.domain.DistributionTargetType;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentDistributionRepository
    extends JpaRepository<DocumentDistribution, UUID> {

  List<DocumentDistribution> findByDocumentIdOrderByDistributedAtDesc(UUID documentId);

  boolean existsByDocumentIdAndTargetTypeAndTargetRef(
      UUID documentId, DistributionTargetType targetType, String targetRef);

  /**
   * Distinct documents distributed to any of the caller's identities: their user login (USER
   * targets) or one of their role codes (ROLE targets) or service codes (SERVICE targets). The
   * matching pairs are pre-computed by the caller as (targetType, targetRef) tuples flattened into
   * two parallel lists to keep the query portable.
   */
  @Query("""
      select distinct dd.document.id from DocumentDistribution dd
      where (dd.targetType = com.navigation.documents.domain.DistributionTargetType.USER
             and dd.targetRef = :login)
         or (dd.targetType = com.navigation.documents.domain.DistributionTargetType.ROLE
             and dd.targetRef in :roles)
         or (dd.targetType = com.navigation.documents.domain.DistributionTargetType.SERVICE
             and dd.targetRef in :services)
      """)
  List<UUID> findDocumentIdsDistributedTo(
      @Param("login") String login,
      @Param("roles") Collection<String> roles,
      @Param("services") Collection<String> services);
}
