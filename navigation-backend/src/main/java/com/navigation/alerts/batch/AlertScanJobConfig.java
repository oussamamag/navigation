package com.navigation.alerts.batch;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Définition du job Spring Batch « alertScanJob » (une étape : le scan des alertes). */
@Configuration
public class AlertScanJobConfig {

  public static final String JOB_NAME = "alertScanJob";

  @Bean
  public Step alertScanStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
      AlertScanTasklet tasklet) {
    return new StepBuilder("alertScanStep", jobRepository)
        .tasklet(tasklet, transactionManager)
        .build();
  }

  @Bean
  public Job alertScanJob(JobRepository jobRepository, Step alertScanStep) {
    return new JobBuilder(JOB_NAME, jobRepository)
        .start(alertScanStep)
        .build();
  }
}
