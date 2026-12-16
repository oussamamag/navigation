package com.navigation.anomalies.repository;

import com.navigation.anomalies.domain.Anomaly;
import com.navigation.anomalies.domain.AnomalyReviewStatus;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AnomalyRepository
    extends JpaRepository<Anomaly, UUID>, JpaSpecificationExecutor<Anomaly> {

  boolean existsByDedupeKey(String dedupeKey);

  long countByReviewStatus(AnomalyReviewStatus reviewStatus);
}
