package com.navigation.audit.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.audit.service.AuditService;
import com.navigation.audit.web.AuditDtos.AuditChangeResponse;
import com.navigation.audit.web.AuditDtos.AuditLogResponse;
import com.navigation.audit.web.AuditDtos.AuditPage;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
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
 * Verifies the {@code @PreAuthorize} gate on {@link AuditController} with the real {@link
 * NavigationPermissionEvaluator} — same lightweight pattern as the other controller-authz tests
 * in this codebase (e.g. {@code AdminSettingsControllerAuthzTest}).
 *
 * <p>Per the RBAC matrix (SPEC §8, "Audit" row), only ADMIN/SUPERVISEUR/QUALITE hold {@code
 * AUDIT:READ}; ATC/PISTE/AIS/RH_FORMATION/CONSULTATION do not. There is deliberately no separate
 * endpoint for the before/after diff (SPEC §9.4) — {@link AuditDtos.AuditLogResponse#changes()} is
 * embedded directly in the search response, so the single {@code AUDIT:READ} gate already covers
 * reading the diff; this test also confirms that embedding survives the permission check (i.e. a
 * principal who is allowed to search the trail does receive the {@code changes} list).
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AuditControllerAuthzTest.TestConfig.class)
class AuditControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    AuditService auditService() {
      return mock(AuditService.class);
    }

    @Bean
    AuditController auditController(AuditService service) {
      return new AuditController(service);
    }
  }

  @Autowired private AuditController controller;
  @Autowired private AuditService service;

  @Test
  @WithMockUser(authorities = {"FLIGHTS:READ", "AGENTS:READ"})
  void searchDeniedWithoutAuditRead() {
    assertThatThrownBy(() -> controller.search(null, null, null, null, 0, 25))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "AUDIT:READ")
  void searchAllowedWithAuditRead() {
    UUID logId = UUID.randomUUID();
    AuditLogResponse entry = new AuditLogResponse(
        logId, Instant.now(), "rh", "UPDATE", "PUT", "/api/v1/users/" + UUID.randomUUID(), 200,
        "127.0.0.1", List.of(new AuditChangeResponse("enabled", "true", "false")));
    when(service.search(any(), any(), any(), any(), anyInt(), anyInt()))
        .thenReturn(new AuditPage(List.of(entry), 1, 0, 25));

    AuditPage page = controller.search(null, null, null, null, 0, 25);

    assertThat(page.content()).hasSize(1);
    // The diff is embedded in the same response the AUDIT:READ gate already protects — no
    // separate, unguarded path exposes it.
    assertThat(page.content().get(0).changes()).extracting(AuditChangeResponse::field)
        .containsExactly("enabled");
  }

  @Test
  @WithMockUser(authorities = "AUDIT:ADMIN")
  void searchAllowedWithModuleAdminWildcard() {
    when(service.search(any(), any(), any(), any(), anyInt(), anyInt()))
        .thenReturn(new AuditPage(List.of(), 0, 0, 25));

    assertThat(controller.search(null, null, null, null, 0, 25).content()).isEmpty();
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void searchDeniedForAdminModuleReadAlone() {
    // Administration (ADMIN:*) and Audit (AUDIT:*) are distinct modules in the RBAC matrix (SPEC
    // §8) — a principal who can read admin settings must not thereby read the audit trail.
    assertThatThrownBy(() -> controller.search(null, null, null, null, 0, 25))
        .isInstanceOf(AccessDeniedException.class);
  }
}
