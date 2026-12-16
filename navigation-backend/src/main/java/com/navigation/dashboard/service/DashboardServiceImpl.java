package com.navigation.dashboard.service;

import com.navigation.agents.service.AgentService;
import com.navigation.agents.web.ExpiringCertificationResponse;
import com.navigation.alerts.domain.Alert;
import com.navigation.alerts.domain.AlertStatus;
import com.navigation.alerts.repository.AlertRepository;
import com.navigation.anomalies.domain.AnomalyReviewStatus;
import com.navigation.anomalies.repository.AnomalyRepository;
import com.navigation.common.exception.BadRequestException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.dashboard.web.DashboardDtos.DashboardSummary;
import com.navigation.dashboard.web.DashboardDtos.NotificationItem;
import com.navigation.dashboard.web.DashboardDtos.SiteRef;
import com.navigation.dashboard.web.DashboardDtos.TrafficBlock;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import com.navigation.sites.service.SiteService;
import com.navigation.sites.web.SupervisionDtos.SupervisionReport;
import com.navigation.sites.web.SupervisionDtos.SupervisionRow;
import com.navigation.statistics.service.StatisticsService;
import com.navigation.statistics.web.StatisticsDtos.Overview;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consolidated command dashboard (Phase 4.2). Pure composition layer — it holds no entity and owns
 * no aggregation of its own: traffic comes from {@link StatisticsService#overview}, the workforce
 * roll-up from {@link SiteService#supervision}, and the remaining counts from each owning module's
 * repository. Every cross-module KPI is gated server-side via the shared
 * {@link NavigationPermissionEvaluator}, so a caller only ever receives figures it is entitled to (the
 * rest come back {@code null}); traffic stays global because flights are not site-attributable.
 */
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

  /** Cap the aircraft-type breakdown so the tile chart stays legible. */
  private static final int AIRCRAFT_TOP_N = 8;

  /** Cap on each notification source before the merge, so one source can't crowd out the other. */
  private static final int NOTIFICATIONS_PER_SOURCE = 5;

  /** Cap on the merged notifications feed. */
  private static final int NOTIFICATIONS_TOTAL = 8;

  private final StatisticsService statistics;
  private final SiteService sites;
  private final NavigationPermissionEvaluator permissions;
  private final DocumentRepository documents;
  private final AlertRepository alerts;
  private final AnomalyRepository anomalies;
  private final AgentService agentService;

  @Override
  @Transactional(readOnly = true)
  public DashboardSummary summary(UUID siteId, Instant from, Instant to, Authentication auth) {
    if (from != null && to != null && from.isAfter(to)) {
      throw new BadRequestException("Invalid window: 'from' must not be after 'to'");
    }

    TrafficBlock traffic = traffic(from, to);

    Long documentsCount = has(auth, "DOCUMENTS", "READ") ? documents.count() : null;
    Long openAlerts =
        has(auth, "ALERTS", "READ") ? alerts.countByStatus(AlertStatus.OPEN) : null;
    Long openAnomalies =
        has(auth, "ANOMALIES", "READ")
            ? anomalies.countByReviewStatus(AnomalyReviewStatus.NEW)
            : null;

    boolean canReadAgents = has(auth, "AGENTS", "READ");

    SiteRef siteRef = null;
    Long agentsCount = null;
    Long certificationsExpiringSoon = null;
    int expiryWindowDays = 0;

    // Only touch the supervision roll-up when it feeds an entitled figure or a scoping request.
    if (canReadAgents || siteId != null) {
      if (siteId != null && !has(auth, "SITES", "READ")) {
        throw new AccessDeniedException("SITES:READ is required to scope the dashboard to a site");
      }
      SupervisionReport report = sites.supervision();
      expiryWindowDays = report.expiryWindowDays();

      SupervisionRow scope;
      if (siteId != null) {
        scope = report.rows().stream()
            .filter(r -> siteId.equals(r.siteId()))
            .findFirst()
            .orElseThrow(() -> new NotFoundException("Site not found: " + siteId));
        siteRef = new SiteRef(scope.siteId(), scope.code(), scope.name());
      } else {
        scope = report.totals();
      }

      if (canReadAgents) {
        agentsCount = scope.agentsCount();
        certificationsExpiringSoon = scope.certificationsExpiringSoon();
      }
    }

    List<NotificationItem> notifications = notifications(auth, canReadAgents, expiryWindowDays);

    return new DashboardSummary(
        Instant.now(), from, to, siteRef, siteRef != null,
        traffic, documentsCount, openAlerts, openAnomalies,
        agentsCount, certificationsExpiringSoon, expiryWindowDays, notifications);
  }

  /**
   * Recent-event feed for the dashboard's "Notifications" panel (SPEC §7 page-1): the most recent
   * open alerts ({@code ALERTS:READ}) merged with certifications nearing expiry
   * ({@code AGENTS:READ}), newest first. Each source is capped before the merge so neither one can
   * crowd out the other; a caller with neither permission gets an empty (not {@code null}) list.
   */
  private List<NotificationItem> notifications(
      Authentication auth, boolean canReadAgents, int expiryWindowDays) {
    List<NotificationItem> fromAlerts = has(auth, "ALERTS", "READ")
        ? alerts.findTop8ByStatusOrderByCreatedAtDesc(AlertStatus.OPEN).stream()
            .limit(NOTIFICATIONS_PER_SOURCE)
            .map(this::toNotification)
            .toList()
        : List.of();

    List<NotificationItem> fromCertifications = canReadAgents
        ? agentService.expiring(expiryWindowDays).stream()
            .limit(NOTIFICATIONS_PER_SOURCE)
            .map(this::toNotification)
            .toList()
        : List.of();

    return Stream.concat(fromAlerts.stream(), fromCertifications.stream())
        .sorted(Comparator.comparing(NotificationItem::occurredAt).reversed())
        .limit(NOTIFICATIONS_TOTAL)
        .toList();
  }

  private NotificationItem toNotification(Alert a) {
    return new NotificationItem(
        "ALERT", a.getId(), a.getTitle(), a.getMessage(), a.getSeverity().name(),
        a.getCreatedAt(), "/alerts");
  }

  private NotificationItem toNotification(ExpiringCertificationResponse c) {
    return new NotificationItem(
        "CERTIFICATION_EXPIRY",
        c.certificationId(),
        "Certification à renouveler — " + c.agentName(),
        c.typeName() + " expire le " + c.expiryDate(),
        c.status().name(),
        c.expiryDate().atStartOfDay(ZoneOffset.UTC).toInstant(),
        "/agents/" + c.agentId());
  }

  private TrafficBlock traffic(Instant from, Instant to) {
    Overview o = statistics.overview(from, to);
    long onTime = Math.max(0, o.totalFlights() - o.delayed() - o.cancelled());
    double onTimeRatePct = pct(onTime, o.totalFlights());
    return new TrafficBlock(
        o.totalFlights(),
        o.delayed(),
        o.cancelled(),
        onTime,
        o.delayRatePct(),
        o.cancellationRatePct(),
        onTimeRatePct,
        o.distinctAirlines(),
        false, // flights are not site-attributable — always global
        o.byStatus(),
        o.byAircraftType().stream().limit(AIRCRAFT_TOP_N).toList(),
        o.monthly(),
        o.byHour());
  }

  private boolean has(Authentication auth, String module, String action) {
    return permissions.hasPermission(auth, module, action);
  }

  private static double pct(long part, long total) {
    return total == 0 ? 0.0 : Math.round(part * 1000.0 / total) / 10.0;
  }
}
