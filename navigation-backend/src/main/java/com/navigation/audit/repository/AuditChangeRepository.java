package com.navigation.audit.repository;

import com.navigation.audit.domain.AuditChange;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditChangeRepository extends JpaRepository<AuditChange, UUID> {

  List<AuditChange> findByAuditLogIdInOrderByFieldNameAsc(Collection<UUID> auditLogIds);
}
