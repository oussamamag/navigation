package com.navigation.agents.repository;

import com.navigation.agents.domain.OrgService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrgServiceRepository extends JpaRepository<OrgService, UUID> {

  Optional<OrgService> findByCode(String code);

  List<OrgService> findBySiteId(UUID siteId);

  long countBySiteId(UUID siteId);

  boolean existsBySiteId(UUID siteId);
}
