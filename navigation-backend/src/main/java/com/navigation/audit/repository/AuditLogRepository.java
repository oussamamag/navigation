package com.navigation.audit.repository;

import com.navigation.audit.domain.AuditLog;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

  // All params are non-null (empty strings / epoch..far-future bounds) so PostgreSQL can type the
  // bind parameters — a null in a comparison is otherwise rejected as an undetermined type.
  @Query("""
      select a from AuditLog a
      where (:actor = '' or lower(a.actor) like lower(concat('%', :actor, '%')))
        and (:action = '' or a.action = :action)
        and a.createdAt >= :from
        and a.createdAt <= :to
      order by a.createdAt desc
      """)
  Page<AuditLog> search(
      @Param("actor") String actor,
      @Param("action") String action,
      @Param("from") Instant from,
      @Param("to") Instant to,
      Pageable pageable);
}
