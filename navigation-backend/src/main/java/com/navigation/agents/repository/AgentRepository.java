package com.navigation.agents.repository;

import com.navigation.agents.domain.Agent;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentRepository extends JpaRepository<Agent, UUID> {

  boolean existsByMatricule(String matricule);
}
