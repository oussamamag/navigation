package com.navigation.alerts.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.alerts.service.AlertGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.StepContribution;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.repeat.RepeatStatus;

@ExtendWith(MockitoExtension.class)
class AlertScanTaskletTest {

  @Mock
  private AlertGenerator alertGenerator;

  @Test
  void runsTheAlertScanOnceAndReportsCreatedAlerts() {
    when(alertGenerator.generateAll()).thenReturn(3);
    AlertScanTasklet tasklet = new AlertScanTasklet(alertGenerator);
    StepContribution contribution =
        new StepExecution("alertScanStep", new JobExecution(1L)).createStepContribution();

    RepeatStatus status = tasklet.execute(contribution, new ChunkContext(null));

    assertThat(status).isEqualTo(RepeatStatus.FINISHED);
    assertThat(contribution.getWriteCount()).isEqualTo(3);
    verify(alertGenerator).generateAll();
  }
}
