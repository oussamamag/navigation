package com.navigation.agents.repository;

import com.navigation.agents.domain.MedicalVisit;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MedicalVisitRepository extends JpaRepository<MedicalVisit, UUID> {

  List<MedicalVisit> findByAgentIdOrderByVisitDateDesc(UUID agentId);

  /**
   * Each agent's most recent visit, when its {@code nextDueDate} is at or before the cutoff — the
   * candidates for medical-fitness due-date alerts. Older, superseded visits are not re-alerted.
   */
  @Query("""
      select mv from MedicalVisit mv
      where mv.nextDueDate is not null
        and mv.nextDueDate <= :cutoff
        and mv.visitDate = (
          select max(mv2.visitDate) from MedicalVisit mv2 where mv2.agent = mv.agent
        )
      order by mv.nextDueDate asc
      """)
  List<MedicalVisit> findLatestPerAgentDueOnOrBefore(@Param("cutoff") LocalDate cutoff);
}
