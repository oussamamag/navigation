package com.navigation.alerts.batch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Déclenche le job Spring Batch de scan des alertes à intervalle régulier. Chaque lancement reçoit
 * un paramètre horodaté unique, afin que chaque exécution soit tracée séparément.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertScanScheduler {

  private final JobLauncher jobLauncher;
  private final Job alertScanJob;

  @Scheduled(fixedDelayString = "${navigation.alerts.scan-interval-ms:300000}", initialDelay = 20000)
  public void launch() {
    try {
      JobParameters params = new JobParametersBuilder()
          .addLong("runAt", System.currentTimeMillis())
          .toJobParameters();
      JobExecution execution = jobLauncher.run(alertScanJob, params);
      log.debug("Job {} terminé avec le statut {}", AlertScanJobConfig.JOB_NAME, execution.getStatus());
    } catch (Exception e) {
      log.error("Échec du job {} : {}", AlertScanJobConfig.JOB_NAME, e.getMessage(), e);
    }
  }
}
