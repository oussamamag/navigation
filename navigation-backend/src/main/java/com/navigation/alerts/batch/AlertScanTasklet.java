package com.navigation.alerts.batch;

import com.navigation.alerts.service.AlertGenerator;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

/**
 * Étape Spring Batch unique du job de scan des alertes : appelle le générateur d'alertes une fois
 * par exécution. Le résultat (nombre d'alertes créées) est remonté dans le contexte de l'étape,
 * donc visible dans le journal des exécutions (BATCH_STEP_EXECUTION).
 */
@Component
@RequiredArgsConstructor
public class AlertScanTasklet implements Tasklet {

  private final AlertGenerator alertGenerator;

  @Override
  public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
    int created = alertGenerator.generateAll();
    contribution.incrementWriteCount(created);
    return RepeatStatus.FINISHED;
  }
}
