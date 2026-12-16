package com.navigation.agents.repository;

import com.navigation.agents.domain.CertificationType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CertificationTypeRepository extends JpaRepository<CertificationType, UUID> {

  Optional<CertificationType> findByCode(String code);

  boolean existsByCode(String code);

  List<CertificationType> findAllByActiveTrueOrderByNameAsc();
}
