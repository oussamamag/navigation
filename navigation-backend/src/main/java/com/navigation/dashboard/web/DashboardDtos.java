package com.navigation.dashboard.web;

import com.navigation.statistics.web.StatisticsDtos.CategoryCount;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read-only DTOs for the consolidated command dashboard (Phase 4.2). This is a composition layer:
 * every figure is sourced from an existing module (statistics, sites supervision, documents,
 * alerts, anomalies) — nothing is re-aggregated here.
 */
public final class DashboardDtos {

  private DashboardDtos() {}

  /** The site a summary is scoped to. {@code null} on the response means "all stations". */
  public record SiteRef(UUID id, String code, String name) {}

  /**
   * Traffic KPIs and breakdowns. Always global — flights key off airports (origin/destination),
   * not the ANS station, so they are not site-attributable. {@code siteScoped} is therefore always
   * {@code false}; the field exists so the UI can honestly label the block "toutes stations".
   *
   * <p>{@code onTime} counts flights that are neither delayed nor cancelled (a punctuality proxy —
   * the overview carries no actual-vs-scheduled comparison), and {@code onTimeRatePct} is its share
   * of the total.
   */
  public record TrafficBlock(
      long totalFlights,
      long delayed,
      long cancelled,
      long onTime,
      double delayRatePct,
      double cancellationRatePct,
      double onTimeRatePct,
      long distinctAirlines,
      boolean siteScoped,
      List<CategoryCount> byStatus,
      List<CategoryCount> byAircraftType,
      List<CategoryCount> monthly,
      List<CategoryCount> byHour) {}

  /**
   * A single row in the dashboard's "Notifications" feed (SPEC §7 page-1 mockup). Sourced from
   * recent open alerts ({@code kind = "ALERT"}) and certifications nearing expiry
   * ({@code kind = "CERTIFICATION_EXPIRY"}) — no new domain concept, pure surfacing of existing
   * data. {@code severity} carries the alert's {@code AlertSeverity} name or the certification's
   * {@code ExpiryStatus} name, depending on {@code kind}. {@code route} is a frontend-relative path
   * (e.g. {@code "/alerts"} or {@code "/agents/{agentId}"}) the UI can link the row to.
   */
  public record NotificationItem(
      String kind,
      UUID id,
      String title,
      String detail,
      String severity,
      Instant occurredAt,
      String route) {}

  /**
   * Consolidated dashboard payload.
   *
   * <p>The cross-module KPIs are {@code null} when the caller lacks the matching permission
   * (server-side RBAC, mirroring the client's em-dash fallback but enforced): {@code documentsCount}
   * needs {@code DOCUMENTS:READ}, {@code openAlerts} needs {@code ALERTS:READ}, {@code openAnomalies}
   * needs {@code ANOMALIES:READ}, and {@code agentsCount}/{@code certificationsExpiringSoon} need
   * {@code AGENTS:READ}.
   *
   * <p>{@code site} is non-null only when the request scoped to a specific site (requires
   * {@code SITES:READ}); {@code workforceSiteScoped} then flags that {@code agentsCount} and
   * {@code certificationsExpiringSoon} count that site only. Traffic stays global regardless.
   *
   * <p>{@code from}/{@code to} echo the resolved window (both {@code null} = unbounded / all time).
   *
   * <p>{@code notifications} merges recent open alerts ({@code ALERTS:READ}) and
   * certifications nearing expiry ({@code AGENTS:READ}) into a single, most-recent-first feed; it
   * is an empty list (never {@code null}) when the caller holds neither permission.
   */
  public record DashboardSummary(
      Instant generatedAt,
      Instant from,
      Instant to,
      SiteRef site,
      boolean workforceSiteScoped,
      TrafficBlock traffic,
      Long documentsCount,
      Long openAlerts,
      Long openAnomalies,
      Long agentsCount,
      Long certificationsExpiringSoon,
      int expiryWindowDays,
      List<NotificationItem> notifications) {}
}
