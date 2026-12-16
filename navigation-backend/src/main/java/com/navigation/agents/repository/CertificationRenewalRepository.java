package com.navigation.agents.repository;

import com.navigation.agents.domain.CertificationRenewal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CertificationRenewalRepository extends JpaRepository<CertificationRenewal, UUID> {

  List<CertificationRenewal> findByCertificationIdOrderByRenewedAtDesc(UUID certificationId);
}
