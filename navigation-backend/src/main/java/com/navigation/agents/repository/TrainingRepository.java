package com.navigation.agents.repository;

import com.navigation.agents.domain.Training;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingRepository extends JpaRepository<Training, UUID> {

  List<Training> findByAgentIdOrderByCompletionDateDesc(UUID agentId);
}
