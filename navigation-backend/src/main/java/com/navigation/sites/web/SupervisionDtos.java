package com.navigation.sites.web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read-only supervision roll-up DTOs (Phase 4.1). */
public final class SupervisionDtos {

  private SupervisionDtos() {}

  /**
   * Per-site aggregation. {@code siteId}/{@code code} are {@code null} for the synthetic
   * "unassigned" bucket that groups services (and their agents) not yet attached to a site.
   */
  public record SupervisionRow(
      UUID siteId,
      String code,
      String name,
      boolean active,
      long servicesCount,
      long agentsCount,
      long staffActive,
      long certificationsExpiringSoon) {}

  /**
   * The full supervision snapshot: one row per site (plus the unassigned bucket when non-empty) and
   * a {@code totals} row summing every column. {@code expiryWindowDays} is the warning window used
   * for {@code certificationsExpiringSoon}.
   */
  public record SupervisionReport(
      List<SupervisionRow> rows,
      SupervisionRow totals,
      int expiryWindowDays,
      Instant generatedAt) {}
}
