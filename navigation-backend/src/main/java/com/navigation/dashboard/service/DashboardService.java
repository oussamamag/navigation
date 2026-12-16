package com.navigation.dashboard.service;

import com.navigation.dashboard.web.DashboardDtos.DashboardSummary;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.core.Authentication;

public interface DashboardService {

  /**
   * Compose the consolidated dashboard summary for the given caller.
   *
   * @param siteId optional site to scope the workforce KPIs to (requires {@code SITES:READ});
   *     {@code null} keeps them global. An unknown id is a 404.
   * @param from optional inclusive window start (echoed back); {@code null} = unbounded
   * @param to optional inclusive window end (echoed back); {@code null} = unbounded
   * @param auth the current principal — cross-module KPIs are gated against its authorities
   */
  DashboardSummary summary(UUID siteId, Instant from, Instant to, Authentication auth);
}
