package com.navigation.agents.repository;

import com.navigation.agents.domain.Certification;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CertificationRepository extends JpaRepository<Certification, UUID> {

  /** Certifications with an expiry date at or before the cutoff (expiring soon or already expired). */
  List<Certification> findByExpiryDateLessThanEqualOrderByExpiryDateAsc(LocalDate cutoff);
}
