package com.navigation.integrations.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.integrations.service.FlightExportService;
import com.navigation.integrations.service.FlightImportParser;
import com.navigation.integrations.service.FlightImportService;
import com.navigation.integrations.web.IntegrationDtos.FlightImportRequest;
import com.navigation.integrations.web.IntegrationDtos.ImportReport;
import com.navigation.security.ldap.LdapProperties;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Verifies the {@code @PreAuthorize} gates on {@link IntegrationController} with the real
 * {@link NavigationPermissionEvaluator} (SPEC §8, Flights row = RCUE). Import (JSON/CSV/XLSX)
 * requires {@code FLIGHTS:CREATE}, export (JSON/CSV/XLSX) requires {@code FLIGHTS:EXPORT}, and the
 * LDAP status summary requires {@code ADMIN} — a principal holding only reads/exports cannot reach it.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = IntegrationControllerAuthzTest.TestConfig.class)
class IntegrationControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    FlightImportService importService() {
      return mock(FlightImportService.class);
    }

    @Bean
    FlightExportService exportService() {
      return mock(FlightExportService.class);
    }

    @Bean
    FlightImportParser importParser() {
      return mock(FlightImportParser.class);
    }

    @Bean
    LdapProperties ldapProperties() {
      return new LdapProperties();
    }

    @Bean
    IntegrationController controller(FlightImportService i, FlightExportService e,
        FlightImportParser p, LdapProperties props) {
      return new IntegrationController(i, e, p, props);
    }
  }

  @Autowired private IntegrationController controller;
  @Autowired private FlightImportService importService;
  @Autowired private FlightExportService exportService;

  private static FlightImportRequest oneRow() {
    return new FlightImportRequest(List.of());
  }

  // --- import: requires FLIGHTS:CREATE -------------------------------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void importDeniedWithoutCreate() {
    assertThatThrownBy(() -> controller.importJson(oneRow()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:CREATE")
  void importAllowedWithCreate() {
    when(importService.importFlights(any()))
        .thenReturn(new ImportReport(0, 0, 0, 0, 0, List.of()));
    assertThat(controller.importJson(oneRow()).total()).isZero();
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void importCsvDeniedWithoutCreate() {
    assertThatThrownBy(() -> controller.importCsv(new byte[] {'a'}))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void importXlsxDeniedWithoutCreate() {
    assertThatThrownBy(() -> controller.importXlsx(new byte[] {'a'}))
        .isInstanceOf(AccessDeniedException.class);
  }

  // --- export: requires FLIGHTS:EXPORT -------------------------------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void exportJsonDeniedWithoutExport() {
    assertThatThrownBy(() -> controller.exportJson(null, null, null, null, null))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:EXPORT")
  void exportJsonAllowedWithExport() {
    when(exportService.exportJson(any(), any(), any(), any(), any())).thenReturn(List.of());
    // No AccessDeniedException thrown == authorized.
    assertThat(controller.exportJson(null, null, null, null, null)).isEmpty();
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:CREATE")
  void exportCsvDeniedWithoutExport() {
    assertThatThrownBy(() -> controller.exportCsv(null, null, null, null, null))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:CREATE")
  void exportXlsxDeniedWithoutExport() {
    assertThatThrownBy(() -> controller.exportXlsx(null, null, null, null, null))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:EXPORT")
  void exportXlsxAllowedWithExport() {
    when(exportService.exportExcel(any(), any(), any(), any(), any())).thenReturn(new byte[] {1});
    assertThat(controller.exportXlsx(null, null, null, null, null).getBody()).containsExactly(1);
  }

  // --- LDAP status: requires ADMIN -----------------------------------------

  @Test
  @WithMockUser(authorities = {"FLIGHTS:EXPORT", "USERS:READ"})
  void ldapStatusDeniedForNonAdmin() {
    assertThatThrownBy(() -> controller.ldapStatus()).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "*")
  void ldapStatusAllowedForAdminWildcard() {
    assertThat(controller.ldapStatus().enabled()).isFalse();
  }
}
