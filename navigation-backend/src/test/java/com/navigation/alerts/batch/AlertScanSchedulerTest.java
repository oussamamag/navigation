package com.navigation.alerts.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.launch.JobLauncher;

@ExtendWith(MockitoExtension.class)
class AlertScanSchedulerTest {

  @Mock
  private JobLauncher jobLauncher;

  @Mock
  private Job alertScanJob;

  @Test
  void launchesTheAlertScanJobWithAUniqueTimestampParameter() throws Exception {
    when(jobLauncher.run(eq(alertScanJob), any(JobParameters.class)))
        .thenReturn(new JobExecution(1L));
    AlertScanScheduler scheduler = new AlertScanScheduler(jobLauncher, alertScanJob);

    scheduler.launch();

    ArgumentCaptor<JobParameters> captor = ArgumentCaptor.forClass(JobParameters.class);
    verify(jobLauncher).run(eq(alertScanJob), captor.capture());
    assertThat(captor.getValue().getLong("runAt")).isNotNull();
  }

  @Test
  void aFailedLaunchDoesNotPropagateOutOfTheScheduler() throws Exception {
    when(jobLauncher.run(eq(alertScanJob), any(JobParameters.class)))
        .thenThrow(new IllegalStateException("base indisponible"));
    AlertScanScheduler scheduler = new AlertScanScheduler(jobLauncher, alertScanJob);

    assertThatCode(scheduler::launch).doesNotThrowAnyException(); // l'erreur est journalisée

  }
}
