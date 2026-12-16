package com.navigation.sites.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import com.navigation.sites.service.SiteService;
import com.navigation.sites.web.SupervisionDtos.SupervisionReport;
import com.navigation.sites.web.SupervisionDtos.SupervisionRow;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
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
 * Verifies the {@code @PreAuthorize} gates on {@link SiteController} with the real
 * {@link NavigationPermissionEvaluator} — no web/DB context. Confirms SPEC §8: reads (list + supervision)
 * need {@code SITES:READ}, while each mutation needs its own verb permission, so a read-only
 * principal (e.g. CONSULTATION/ATC holding only {@code AGENTS:READ}) cannot create/update/delete.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = SiteControllerAuthzTest.TestConfig.class)
class SiteControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    SiteService siteService() {
      return mock(SiteService.class);
    }

    @Bean
    SiteController siteController(SiteService service) {
      return new SiteController(service);
    }
  }

  @Autowired private SiteController controller;
  @Autowired private SiteService service;

  private static SiteRequest sample() {
    return new SiteRequest("ALG", "Alger", "DAAG", "Alger", "Algerie", "Africa/Algiers",
        true, 36.69, 3.21);
  }

  private static SupervisionReport emptyReport() {
    return new SupervisionReport(List.of(),
        new SupervisionRow(null, "TOTAL", "Tous les sites", true, 0, 0, 0, 0), 30, Instant.now());
  }

  // --- reads: require SITES:READ -------------------------------------------

  @Test
  @WithMockUser(authorities = "AGENTS:READ")
  void listDeniedWithoutSitesRead() {
    assertThatThrownBy(() -> controller.list()).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "SITES:READ")
  void listAllowedWithSitesRead() {
    when(service.list()).thenReturn(List.of());
    assertThat(controller.list()).isEmpty();
  }

  @Test
  @WithMockUser(authorities = "AGENTS:READ")
  void supervisionDeniedWithoutSitesRead() {
    assertThatThrownBy(() -> controller.supervision()).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "SITES:READ")
  void supervisionAllowedWithSitesRead() {
    when(service.supervision()).thenReturn(emptyReport());
    assertThat(controller.supervision().expiryWindowDays()).isEqualTo(30);
  }

  // --- mutations: require the matching verb permission ---------------------

  @Test
  @WithMockUser(authorities = "SITES:READ")
  void createDeniedWithOnlyReadPermission() {
    assertThatThrownBy(() -> controller.create(sample()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "SITES:CREATE")
  void createAllowedWithCreatePermission() {
    when(service.create(any())).thenReturn(mock(SiteResponse.class));
    controller.create(sample()); // no exception == authorized
  }

  @Test
  @WithMockUser(authorities = "SITES:READ")
  void updateDeniedWithOnlyReadPermission() {
    assertThatThrownBy(() -> controller.update(UUID.randomUUID(), sample()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "SITES:READ")
  void deleteDeniedWithOnlyReadPermission() {
    assertThatThrownBy(() -> controller.delete(UUID.randomUUID()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "SITES:DELETE")
  void deleteAllowedWithDeletePermission() {
    UUID id = UUID.randomUUID();
    controller.delete(id); // no exception == authorized; service is mocked
  }

  @Test
  @WithMockUser(authorities = "*")
  void adminWildcardAllowsEverything() {
    when(service.create(any())).thenReturn(mock(SiteResponse.class));
    when(service.supervision()).thenReturn(emptyReport());
    controller.create(sample());
    controller.supervision();
    controller.delete(UUID.randomUUID());
  }

  @Test
  @WithMockUser(authorities = "SITES:ADMIN")
  void moduleAdminWildcardAllowsMutations() {
    when(service.create(any())).thenReturn(mock(SiteResponse.class));
    controller.create(sample());
    controller.delete(UUID.randomUUID());
  }

  @Test
  @WithMockUser(authorities = {"SITES:READ", "SITES:CREATE"})
  void combinedGrantsResolveIndependently() {
    when(service.list()).thenReturn(List.of());
    when(service.create(any())).thenReturn(mock(SiteResponse.class));
    controller.list();
    controller.create(sample());
    assertThatThrownBy(() -> controller.delete(UUID.randomUUID()))
        .isInstanceOf(AccessDeniedException.class);
  }
}
