package com.navigation.alerts.repository;

import com.navigation.alerts.domain.Alert;
import com.navigation.alerts.domain.AlertStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AlertRepository
    extends JpaRepository<Alert, UUID>, JpaSpecificationExecutor<Alert> {

  boolean existsByDedupeKey(String dedupeKey);

  /** Used to upsert/close the alert raised for a specific apron coordination routing. */
  Optional<Alert> findByDedupeKey(String dedupeKey);

  long countByStatus(AlertStatus status);

  /** Most recent alerts in the given status, for the dashboard notifications feed. */
  List<Alert> findTop8ByStatusOrderByCreatedAtDesc(AlertStatus status);
}
