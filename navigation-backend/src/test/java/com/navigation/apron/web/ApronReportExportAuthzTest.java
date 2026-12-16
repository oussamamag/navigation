package com.navigation.apron.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.apron.service.ApronService;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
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
 * The new PDF/XLSX daily-report endpoints (SPEC §8.2 "génération de rapports") sit behind the
 * same {@code APRON:READ} permission as the existing CSV report — verified with the real
 * {@link NavigationPermissionEvaluator}, no web/DB context.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = ApronReportExportAuthzTest.TestConfig.class)
class ApronReportExportAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    ApronService apronService() {
      return mock(ApronService.class);
    }

    @Bean
    ApronController apronController(ApronService service) {
      return new ApronController(service);
    }
  }

  @Autowired private ApronController controller;
  @Autowired private ApronService service;

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void reportPdfDeniedWithoutApronRead() {
    assertThatThrownBy(() -> controller.reportPdf(null)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void reportExcelDeniedWithoutApronRead() {
    assertThatThrownBy(() -> controller.reportExcel(null)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "APRON:READ")
  void reportPdfAllowedWithApronRead() {
    byte[] pdf = {1, 2, 3};
    when(service.dailyReportPdf(any())).thenReturn(pdf);

    ResponseEntity<byte[]> response = controller.reportPdf(null);

    assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(response.getBody()).isEqualTo(pdf);
    assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo("rapport-piste.pdf");
  }

  @Test
  @WithMockUser(authorities = "APRON:READ")
  void reportExcelAllowedWithApronRead() {
    byte[] xlsx = {4, 5, 6};
    when(service.dailyReportExcel(any())).thenReturn(xlsx);

    ResponseEntity<byte[]> response = controller.reportExcel(null);

    assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(response.getBody()).isEqualTo(xlsx);
    assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo("rapport-piste.xlsx");
  }
}
