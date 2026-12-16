package com.navigation.predictions.repository;

import com.navigation.predictions.domain.PredictionRun;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PredictionRunRepository extends JpaRepository<PredictionRun, UUID> {

  /** Recent runs, newest first — the prediction traceability trail (SPEC §6.2 rule 3). */
  List<PredictionRun> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
