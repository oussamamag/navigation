package com.navigation.statistics.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import com.navigation.statistics.service.StatisticsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * The new PDF/XLSX statistics export endpoints (SPEC §8.4 "export PDF, Excel, CSV") sit behind the
 * same {@code STATISTICS:EXPORT} permission as the existing CSV export — verified with the real
 * {@link NavigationPermissionEvaluator}, no web/DB context.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = StatisticsExportAuthzTest.TestConfig.class)
class StatisticsExportAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    StatisticsService statisticsService() {
      return mock(StatisticsService.class);
    }

    @Bean
    StatisticsController statisticsController(StatisticsService service) {
      return new StatisticsController(service);
    }
  }

  @Autowired private StatisticsController controller;
  @Autowired private StatisticsService service;

  @Test
  @WithMockUser(authorities = "STATISTICS:READ")
  void exportPdfDeniedWithoutStatisticsExport() {
    assertThatThrownBy(() -> controller.exportPdf(null, null)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "STATISTICS:READ")
  void exportExcelDeniedWithoutStatisticsExport() {
    assertThatThrownBy(() -> controller.exportExcel(null, null)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "STATISTICS:EXPORT")
  void exportPdfAllowedWithStatisticsExport() {
    byte[] pdf = {1, 2, 3};
    when(service.exportPdf(any(), any())).thenReturn(pdf);

    ResponseEntity<byte[]> response = controller.exportPdf(null, null);

    assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(response.getBody()).isEqualTo(pdf);
    assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo("statistics.pdf");
  }

  @Test
  @WithMockUser(authorities = "STATISTICS:EXPORT")
  void exportExcelAllowedWithStatisticsExport() {
    byte[] xlsx = {4, 5, 6};
    when(service.exportExcel(any(), any())).thenReturn(xlsx);

    ResponseEntity<byte[]> response = controller.exportExcel(null, null);

    assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(response.getBody()).isEqualTo(xlsx);
    assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo("statistics.xlsx");
  }
}
