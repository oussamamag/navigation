package com.navigation.flights.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.flights.service.FlightService;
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
 * The new PDF/XLSX flight export endpoints (SPEC §8.1 "export des données") must sit behind the
 * exact same {@code FLIGHTS:EXPORT} permission as the existing CSV export — verified here with the
 * real {@link NavigationPermissionEvaluator}, no web/DB context.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = FlightExportAuthzTest.TestConfig.class)
class FlightExportAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    FlightService flightService() {
      return mock(FlightService.class);
    }

    @Bean
    FlightController flightController(FlightService service) {
      return new FlightController(service);
    }
  }

  @Autowired private FlightController controller;
  @Autowired private FlightService service;

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void exportPdfDeniedWithoutFlightsExport() {
    assertThatThrownBy(() -> controller.exportPdf(null, null, null, null, null))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void exportExcelDeniedWithoutFlightsExport() {
    assertThatThrownBy(() -> controller.exportExcel(null, null, null, null, null))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:EXPORT")
  void exportPdfAllowedWithFlightsExport() {
    byte[] pdf = {1, 2, 3};
    when(service.exportPdf(any(), any(), any(), any(), any())).thenReturn(pdf);

    ResponseEntity<byte[]> response = controller.exportPdf(null, null, null, null, null);

    assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(response.getBody()).isEqualTo(pdf);
    assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo("flights.pdf");
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:EXPORT")
  void exportExcelAllowedWithFlightsExport() {
    byte[] xlsx = {4, 5, 6};
    when(service.exportExcel(any(), any(), any(), any(), any())).thenReturn(xlsx);

    ResponseEntity<byte[]> response = controller.exportExcel(null, null, null, null, null);

    assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(response.getBody()).isEqualTo(xlsx);
    assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo("flights.xlsx");
  }
}
