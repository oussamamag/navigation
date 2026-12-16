package com.navigation.admin.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.admin.service.AdminReferenceDataService;
import com.navigation.admin.web.AdminDtos.CategoryResponse;
import com.navigation.admin.web.AdminDtos.CreateCategoryRequest;
import com.navigation.admin.web.AdminDtos.UpdateCategoryRequest;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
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
 * Verifies the {@code @PreAuthorize} gates on {@link AdminReferenceDataController} with the real
 * {@link NavigationPermissionEvaluator} — no web/DB context (same lightweight pattern as
 * {@code AnomalyControllerAuthzTest}/{@code ApronReportExportAuthzTest}).
 *
 * <p>Administration is ADMIN-only (SPEC §8/§9.3): a principal holding a permission from an
 * unrelated module (e.g. {@code AGENTS:READ}, {@code DOCUMENTS:READ}) must be denied even though
 * those roles can read the underlying document categories / certification types elsewhere in the
 * app — reference-data administration is a distinct, narrower permission.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AdminReferenceDataControllerAuthzTest.TestConfig.class)
class AdminReferenceDataControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    AdminReferenceDataService adminReferenceDataService() {
      return mock(AdminReferenceDataService.class);
    }

    @Bean
    AdminReferenceDataController adminReferenceDataController(AdminReferenceDataService service) {
      return new AdminReferenceDataController(service);
    }
  }

  @Autowired private AdminReferenceDataController controller;
  @Autowired private AdminReferenceDataService service;

  // --- reads: require ADMIN:READ -------------------------------------------

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void listDocumentCategoriesDeniedWithoutAdminRead() {
    assertThatThrownBy(controller::listDocumentCategories).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void listDocumentCategoriesAllowedWithAdminRead() {
    when(service.listDocumentCategories())
        .thenReturn(List.of(new CategoryResponse(UUID.randomUUID(), "AIP", "AIP", true)));
    assertThat(controller.listDocumentCategories()).hasSize(1);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void listCertificationTypesAllowedWithAdminRead() {
    when(service.listCertificationTypes()).thenReturn(List.of());
    assertThat(controller.listCertificationTypes()).isEmpty();
  }

  // --- mutations: require ADMIN:CREATE / ADMIN:UPDATE -----------------------

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void createDocumentCategoryDeniedWithOnlyReadPermission() {
    assertThatThrownBy(
        () -> controller.createDocumentCategory(new CreateCategoryRequest("NEWCAT", "Nouvelle")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:CREATE")
  void createDocumentCategoryAllowedWithAdminCreate() {
    when(service.createDocumentCategory(any()))
        .thenReturn(new CategoryResponse(UUID.randomUUID(), "NEWCAT", "Nouvelle", true));
    assertThat(controller.createDocumentCategory(new CreateCategoryRequest("NEWCAT", "Nouvelle")).code())
        .isEqualTo("NEWCAT");
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void updateDocumentCategoryDeniedWithOnlyReadPermission() {
    assertThatThrownBy(
        () -> controller.updateDocumentCategory(UUID.randomUUID(), new UpdateCategoryRequest("x")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:UPDATE")
  void deactivateDocumentCategoryAllowedWithAdminUpdate() {
    UUID id = UUID.randomUUID();
    when(service.setDocumentCategoryActive(id, false))
        .thenReturn(new CategoryResponse(id, "AIP", "AIP", false));
    assertThat(controller.deactivateDocumentCategory(id).active()).isFalse();
  }

  @Test
  @WithMockUser(authorities = "ADMIN:CREATE")
  void deactivateDocumentCategoryDeniedWithOnlyCreatePermission() {
    assertThatThrownBy(() -> controller.deactivateDocumentCategory(UUID.randomUUID()))
        .isInstanceOf(AccessDeniedException.class);
  }

  // --- a role with real app-wide access to the underlying data is still denied here ----------

  @Test
  @WithMockUser(authorities = {"AGENTS:READ", "DOCUMENTS:READ"})
  void unrelatedModuleReadPermissionsDoNotGrantAdminAccess() {
    assertThatThrownBy(controller::listCertificationTypes).isInstanceOf(AccessDeniedException.class);
  }
}
