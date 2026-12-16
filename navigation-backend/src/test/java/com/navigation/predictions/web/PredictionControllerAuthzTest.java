package com.navigation.predictions.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.predictions.domain.PredictionType;
import com.navigation.predictions.service.PredictionService;
import com.navigation.predictions.web.PredictionDtos.AdvisoryNotice;
import com.navigation.predictions.web.PredictionDtos.TrafficForecastRequest;
import com.navigation.predictions.web.PredictionDtos.TrafficForecastResponse;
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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Verifies the {@code @PreAuthorize} gates on {@link PredictionController} with the real
 * {@link NavigationPermissionEvaluator} — no web/DB context. Confirms SPEC §8: prediction reads require
 * {@code STATISTICS:READ}; a principal without it is denied.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = PredictionControllerAuthzTest.TestConfig.class)
class PredictionControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    PredictionService predictionService() {
      return mock(PredictionService.class);
    }

    @Bean
    PredictionController predictionController(PredictionService service) {
      return new PredictionController(service);
    }
  }

  @Autowired private PredictionController controller;
  @Autowired private PredictionService service;

  private final TrafficForecastRequest req = new TrafficForecastRequest(7, 30, null, null);

  private TrafficForecastResponse ok() {
    return new TrafficForecastResponse(UUID.randomUUID(), PredictionType.TRAFFIC, "m", 7, 30,
        null, null, "ÉLEVÉE", "basis", 100, 5.0, List.of(), AdvisoryNotice.standard());
  }

  // --- authorization denied -------------------------------------------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void trafficDeniedWithoutStatisticsRead() {
    assertThatThrownBy(() -> controller.traffic(req, auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void delayRiskDeniedWithoutStatisticsRead() {
    assertThatThrownBy(() -> controller.delayRisk(
        new PredictionDtos.DelayRiskForecastRequest(7, 30, null, null), auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void runsDeniedWithoutStatisticsRead() {
    assertThatThrownBy(() -> controller.runs(20)).isInstanceOf(AccessDeniedException.class);
  }

  // --- authorization allowed ------------------------------------------------

  @Test
  @WithMockUser(authorities = "STATISTICS:READ")
  void trafficAllowedWithStatisticsRead() {
    when(service.forecastTraffic(any(), any())).thenReturn(ok());
    assertThat(controller.traffic(req, auth()).advisory().advisory()).isTrue();
  }

  @Test
  @WithMockUser(authorities = "STATISTICS:READ")
  void runsAllowedWithStatisticsRead() {
    when(service.recentRuns(20)).thenReturn(List.of());
    assertThat(controller.runs(20)).isEmpty();
  }

  private static Authentication auth() {
    return SecurityContextHolder.getContext().getAuthentication();
  }
}
