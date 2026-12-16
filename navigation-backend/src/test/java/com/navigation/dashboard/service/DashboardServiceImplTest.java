package com.navigation.dashboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.navigation.agents.domain.ExpiryStatus;
import com.navigation.agents.service.AgentService;
import com.navigation.agents.web.ExpiringCertificationResponse;
import com.navigation.alerts.domain.Alert;
import com.navigation.alerts.domain.AlertSeverity;
import com.navigation.alerts.domain.AlertStatus;
import com.navigation.alerts.repository.AlertRepository;
import com.navigation.anomalies.domain.AnomalyReviewStatus;
import com.navigation.anomalies.repository.AnomalyRepository;
import com.navigation.common.exception.BadRequestException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.dashboard.web.DashboardDtos.DashboardSummary;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import com.navigation.sites.service.SiteService;
import com.navigation.sites.web.SupervisionDtos.SupervisionReport;
import com.navigation.sites.web.SupervisionDtos.SupervisionRow;
import com.navigation.statistics.service.StatisticsService;
import com.navigation.statistics.web.StatisticsDtos.CategoryCount;
import com.navigation.statistics.web.StatisticsDtos.Overview;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Unit-tests the dashboard composition with the REAL {@link NavigationPermissionEvaluator} so the
 * server-side per-KPI gating is genuinely exercised (SPEC §6.1, §8): a caller only receives the
 * figures its authorities entitle it to, the rest come back {@code null}. Also covers site scoping,
 * unknown-site 404 and the {@code from > to} validation.
 */
@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

  @Mock private StatisticsService statistics;
  @Mock private SiteService sites;
  @Mock private DocumentRepository documents;
  @Mock private AlertRepository alerts;
  @Mock private AnomalyRepository anomalies;
  @Mock private AgentService agentService;

  private DashboardServiceImpl service;

  private final UUID siteId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    service = new DashboardServiceImpl(
        statistics, sites, new NavigationPermissionEvaluator(), documents, alerts, anomalies,
        agentService);
  }

  private static Authentication auth(String... authorities) {
    return new UsernamePasswordAuthenticationToken(
        "tester", "n/a",
        Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList());
  }

  private static Overview sampleOverview() {
    return new Overview(
        100L, 10L, 5L, 10.0, 18.5, 5.0, 7L,
        List.of(new CategoryCount("SCHEDULED", 80), new CategoryCount("DELAYED", 10)),
        List.of(new CategoryCount("A320", 40), new CategoryCount("B738", 30)),
        List.of(new CategoryCount("AH", 50)),
        List.of(new CategoryCount("08", 12)),
        List.of(new CategoryCount("2026-06", 40), new CategoryCount("2026-07", 60)),
        List.of(new CategoryCount("LFPG", 50)),
        List.of(new CategoryCount("LFPO", 50)));
  }

  private SupervisionReport sampleReport() {
    SupervisionRow siteRow = new SupervisionRow(siteId, "ALG", "Alger", true, 3, 6, 5, 2);
    SupervisionRow totals = new SupervisionRow(null, "TOTAL", "Tous les sites", true, 5, 20, 18, 9);
    return new SupervisionReport(List.of(siteRow), totals, 30, Instant.now());
  }

  private static Alert sampleAlert(Instant createdAt) {
    Alert a = new Alert();
    a.setId(UUID.randomUUID());
    a.setSeverity(AlertSeverity.WARNING);
    a.setTitle("Flight AN2023 entered airspace");
    a.setMessage("Flight AN2023 entered controlled airspace");
    a.setDedupeKey(UUID.randomUUID().toString());
    a.setStatus(AlertStatus.OPEN);
    a.setCreatedAt(createdAt);
    return a;
  }

  private static ExpiringCertificationResponse sampleExpiringCert(LocalDate expiryDate) {
    return new ExpiringCertificationResponse(
        UUID.randomUUID(), UUID.randomUUID(), "M001", "J. Smith",
        "MED", "Medical", expiryDate, ExpiryStatus.EXPIRING_SOON);
  }

  // --- happy path: a full principal sees everything ------------------------

  @Test
  void fullPrincipalGetsTrafficAndEveryKpi() {
    when(statistics.overview(any(), any())).thenReturn(sampleOverview());
    when(sites.supervision()).thenReturn(sampleReport());
    when(documents.count()).thenReturn(42L);
    when(alerts.countByStatus(AlertStatus.OPEN)).thenReturn(3L);
    when(anomalies.countByReviewStatus(AnomalyReviewStatus.NEW)).thenReturn(4L);
    when(alerts.findTop8ByStatusOrderByCreatedAtDesc(AlertStatus.OPEN))
        .thenReturn(List.of(sampleAlert(Instant.parse("2026-09-10T08:00:00Z"))));
    when(agentService.expiring(30))
        .thenReturn(List.of(sampleExpiringCert(LocalDate.parse("2026-09-25"))));

    DashboardSummary s = service.summary(null, null, null, auth("*"));

    // traffic block (always global)
    assertThat(s.traffic().totalFlights()).isEqualTo(100);
    assertThat(s.traffic().onTime()).isEqualTo(85); // 100 - 10 delayed - 5 cancelled
    assertThat(s.traffic().onTimeRatePct()).isEqualTo(85.0);
    assertThat(s.traffic().siteScoped()).isFalse();
    assertThat(s.traffic().monthly()).hasSize(2);
    assertThat(s.traffic().byAircraftType()).hasSize(2);

    // cross-module KPIs (from the TOTAL row when unscoped)
    assertThat(s.documentsCount()).isEqualTo(42L);
    assertThat(s.openAlerts()).isEqualTo(3L);
    assertThat(s.openAnomalies()).isEqualTo(4L);
    assertThat(s.agentsCount()).isEqualTo(20L);
    assertThat(s.certificationsExpiringSoon()).isEqualTo(9L);
    assertThat(s.expiryWindowDays()).isEqualTo(30);

    // unscoped
    assertThat(s.site()).isNull();
    assertThat(s.workforceSiteScoped()).isFalse();

    // notifications: one alert + one expiring cert, newest first
    assertThat(s.notifications()).hasSize(2);
    assertThat(s.notifications().get(0).kind()).isEqualTo("CERTIFICATION_EXPIRY");
    assertThat(s.notifications().get(0).route()).startsWith("/agents/");
    assertThat(s.notifications().get(1).kind()).isEqualTo("ALERT");
    assertThat(s.notifications().get(1).route()).isEqualTo("/alerts");
  }

  // --- notifications: sourced, interleaved, capped -------------------------

  @Test
  void notificationsMergeBothSourcesNewestFirstAndCapTotal() {
    when(statistics.overview(any(), any())).thenReturn(sampleOverview());
    when(sites.supervision()).thenReturn(sampleReport());

    // repository already caps at 8 most-recent open alerts; the service caps to 5 before merging.
    List<Alert> fiveAlerts = List.of(
        sampleAlert(Instant.parse("2026-09-15T08:00:00Z")),
        sampleAlert(Instant.parse("2026-09-14T08:00:00Z")),
        sampleAlert(Instant.parse("2026-09-13T08:00:00Z")),
        sampleAlert(Instant.parse("2026-09-12T08:00:00Z")),
        sampleAlert(Instant.parse("2026-09-11T08:00:00Z")));
    when(alerts.findTop8ByStatusOrderByCreatedAtDesc(AlertStatus.OPEN)).thenReturn(fiveAlerts);

    List<ExpiringCertificationResponse> sixCerts = List.of(
        sampleExpiringCert(LocalDate.parse("2026-09-20")),
        sampleExpiringCert(LocalDate.parse("2026-09-21")),
        sampleExpiringCert(LocalDate.parse("2026-09-22")),
        sampleExpiringCert(LocalDate.parse("2026-09-23")),
        sampleExpiringCert(LocalDate.parse("2026-09-24")),
        sampleExpiringCert(LocalDate.parse("2026-09-25")));
    when(agentService.expiring(30)).thenReturn(sixCerts);

    DashboardSummary s =
        service.summary(null, null, null, auth("STATISTICS:READ", "ALERTS:READ", "AGENTS:READ"));

    // total capped at 8, even though 5 alerts + 6 certs (capped to 5) = 10 candidates
    assertThat(s.notifications()).hasSize(8);
    // newest occurredAt first overall; the soonest-expiring certs (future dates) sort first
    assertThat(s.notifications()).isSortedAccordingTo(
        (a, b) -> b.occurredAt().compareTo(a.occurredAt()));
    // only the 5 soonest-expiring certs contributed (the 6th, 2026-09-25, was capped out)
    assertThat(s.notifications())
        .filteredOn(n -> n.kind().equals("CERTIFICATION_EXPIRY"))
        .hasSize(5)
        .noneMatch(n -> n.detail().contains("2026-09-25"));
  }

  // --- server-side RBAC gating: missing permissions -> null fields ---------

  @Test
  void kpisWithoutMatchingPermissionComeBackNull() {
    when(statistics.overview(any(), any())).thenReturn(sampleOverview());
    when(documents.count()).thenReturn(42L);
    when(anomalies.countByReviewStatus(AnomalyReviewStatus.NEW)).thenReturn(4L);

    DashboardSummary s =
        service.summary(null, null, null,
            auth("STATISTICS:READ", "DOCUMENTS:READ", "ANOMALIES:READ"));

    // traffic still populated (endpoint gate is STATISTICS:READ)
    assertThat(s.traffic().totalFlights()).isEqualTo(100);

    // entitled KPIs present
    assertThat(s.documentsCount()).isEqualTo(42L);
    assertThat(s.openAnomalies()).isEqualTo(4L);

    // no ALERTS:READ / AGENTS:READ -> null (supervision never consulted)
    assertThat(s.openAlerts()).isNull();
    assertThat(s.agentsCount()).isNull();
    assertThat(s.certificationsExpiringSoon()).isNull();

    // neither notification source is entitled -> empty list, not null, no 403
    assertThat(s.notifications()).isNotNull().isEmpty();
  }

  // --- site scoping: workforce KPIs narrow to the site ---------------------

  @Test
  void siteScopingNarrowsWorkforceKpisToThatSite() {
    when(statistics.overview(any(), any())).thenReturn(sampleOverview());
    when(sites.supervision()).thenReturn(sampleReport());

    DashboardSummary s =
        service.summary(siteId, null, null,
            auth("STATISTICS:READ", "AGENTS:READ", "SITES:READ"));

    assertThat(s.site()).isNotNull();
    assertThat(s.site().code()).isEqualTo("ALG");
    assertThat(s.workforceSiteScoped()).isTrue();
    // the site row, not the TOTAL row
    assertThat(s.agentsCount()).isEqualTo(6L);
    assertThat(s.certificationsExpiringSoon()).isEqualTo(2L);
    // traffic stays global even when scoped
    assertThat(s.traffic().siteScoped()).isFalse();
    assertThat(s.traffic().totalFlights()).isEqualTo(100);
  }

  @Test
  void unknownSiteIsNotFound() {
    when(statistics.overview(any(), any())).thenReturn(sampleOverview());
    when(sites.supervision()).thenReturn(sampleReport());

    assertThatThrownBy(() ->
        service.summary(UUID.randomUUID(), null, null, auth("STATISTICS:READ", "SITES:READ")))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void siteScopingRequiresSitesRead() {
    when(statistics.overview(any(), any())).thenReturn(sampleOverview());

    // holds AGENTS:READ (so the workforce block runs) but not SITES:READ
    assertThatThrownBy(() ->
        service.summary(siteId, null, null, auth("STATISTICS:READ", "AGENTS:READ")))
        .isInstanceOf(AccessDeniedException.class);
  }

  // --- validation: from > to -----------------------------------------------

  @Test
  void fromAfterToIsRejected() {
    Instant from = Instant.parse("2026-07-31T00:00:00Z");
    Instant to = Instant.parse("2026-07-01T00:00:00Z");

    assertThatThrownBy(() -> service.summary(null, from, to, auth("*")))
        .isInstanceOf(BadRequestException.class);
  }
}
