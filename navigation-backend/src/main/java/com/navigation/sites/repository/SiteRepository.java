package com.navigation.sites.repository;

import com.navigation.sites.domain.Site;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SiteRepository extends JpaRepository<Site, UUID> {

  Optional<Site> findByCode(String code);

  boolean existsByCode(String code);
}
