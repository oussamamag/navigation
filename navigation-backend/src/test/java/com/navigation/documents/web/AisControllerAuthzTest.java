package com.navigation.documents.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.documents.service.AisService;
import com.navigation.documents.web.AisDtos.DistributeRequest;
import com.navigation.documents.web.AisDtos.DistributeTarget;
import com.navigation.documents.domain.DistributionTargetType;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Verifies the {@code @PreAuthorize} gates on {@link AisController} using the real
 * {@link NavigationPermissionEvaluator} and method-security config — no web/DB context. Confirms
 * distribution / receipt-status require DOCUMENTS:CREATE|VALIDATE (SPEC §8) and deny read-only users.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AisControllerAuthzTest.TestConfig.class)
class AisControllerAuthzTest {

  @Configuration
  @org.springframework.context.annotation.Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    AisService aisService() {
      return mock(AisService.class);
    }

    @Bean
    AisController aisController(AisService aisService) {
      return new AisController(aisService);
    }
  }

  @Autowired private AisController controller;
  @Autowired private AisService aisService;

  private final UUID docId = UUID.randomUUID();

  private DistributeRequest request() {
    return new DistributeRequest(
        List.of(new DistributeTarget(DistributionTargetType.ROLE, "ATC")), null);
  }

  // --- authorization denied -------------------------------------------------

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void distributeDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> controller.distribute(docId, request(), auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void receiptStatusDeniedForReadOnlyUser() {
    assertThatThrownBy(() -> controller.receipts(docId))
        .isInstanceOf(AccessDeniedException.class);
  }

  // --- authorization allowed ------------------------------------------------

  @Test
  @WithMockUser(authorities = "DOCUMENTS:CREATE")
  void distributeAllowedForCreator() {
    when(aisService.distribute(org.mockito.ArgumentMatchers.eq(docId),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
        .thenReturn(List.of());
    assertThat(controller.distribute(docId, request(), auth())).isEmpty();
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:VALIDATE")
  void receiptStatusAllowedForValidator() {
    when(aisService.receiptStatus(docId)).thenReturn(
        new AisDtos.ReceiptStatusResponse(docId, "AIP", 0, 0, List.of(), List.of(), List.of()));
    assertThat(controller.receipts(docId).documentId()).isEqualTo(docId);
  }

  private static org.springframework.security.core.Authentication auth() {
    return SecurityContextHolder.getContext().getAuthentication();
  }
}
