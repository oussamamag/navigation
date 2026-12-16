package com.navigation.sites.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.navigation.agents.domain.Agent;
import com.navigation.agents.domain.Certification;
import com.navigation.agents.domain.OrgService;
import com.navigation.agents.repository.AgentRepository;
import com.navigation.agents.repository.CertificationRepository;
import com.navigation.agents.repository.OrgServiceRepository;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.sites.domain.Site;
import com.navigation.sites.repository.SiteRepository;
import com.navigation.sites.web.SiteRequest;
import com.navigation.sites.web.SiteResponse;
import com.navigation.sites.web.SupervisionDtos.SupervisionReport;
import com.navigation.sites.web.SupervisionDtos.SupervisionRow;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Roll-up correctness and CRUD business rules for {@link SiteServiceImpl}. Covers the happy path
 * (supervision counts services/agents/expiring certs per site, plus an "unassigned" bucket and a
 * totals row), a validation/conflict failure (duplicate code) and the delete guard (409 while
 * services are still attached).
 */
@ExtendWith(MockitoExtension.class)
class SiteServiceImplTest {

  @Mock private SiteRepository sites;
  @Mock private OrgServiceRepository services;
  @Mock private AgentRepository agents;
  @Mock private CertificationRepository certifications;

  private SiteServiceImpl service;

  private static final int WARNING_DAYS = 30;

  @BeforeEach
  void setUp() {
    service = new SiteServiceImpl(sites, services, agents, certifications);
    ReflectionTestUtils.setField(service, "warningDays", WARNING_DAYS);
  }

  private static Site site(String code) {
    Site s = new Site();
    s.setId(UUID.randomUUID());
    s.setCode(code);
    s.setName("Site " + code);
    s.setTimezone("Africa/Algiers");
    s.setActive(true);
    return s;
  }

  private static OrgService svc(String code, Site site) {
    OrgService s = new OrgService();
    s.setId(UUID.randomUUID());
    s.setCode(code);
    s.setName("Service " + code);
    s.setSite(site);
    return s;
  }

  private static Agent agent(boolean active, OrgService service) {
    Agent a = new Agent();
    a.setId(UUID.randomUUID());
    a.setActive(active);
    a.setService(service);
    return a;
  }

  private static Certification cert(Agent agent, LocalDate expiry) {
    Certification c = new Certification();
    c.setId(UUID.randomUUID());
    c.setAgent(agent);
    c.setExpiryDate(expiry);
    return c;
  }

  // --- supervision roll-up (happy path) ------------------------------------

  @Test
  void supervisionAggregatesPerSitePlusUnassignedAndTotals() {
    Site alg = site("ALG");
    Site orn = site("ORN");

    OrgService twr = svc("TWR", alg);
    OrgService bdp = svc("BDP", orn);
    OrgService orphan = svc("ORPH", null); // service with no site -> unassigned bucket

    Agent a1 = agent(true, twr);
    Agent a2 = agent(false, twr); // inactive -> counts in agents, not in staffActive
    Agent a3 = agent(true, bdp);
    Agent a4 = agent(true, orphan); // service without a site -> unassigned
    Agent a5 = agent(true, null); // no service at all -> unassigned

    LocalDate today = LocalDate.now();
    Certification soonAlg = cert(a1, today.plusDays(10)); // EXPIRING_SOON -> ALG
    Certification soonOrn = cert(a3, today.plusDays(5)); // EXPIRING_SOON -> ORN
    Certification expired = cert(a1, today.minusDays(5)); // EXPIRED -> excluded

    when(sites.findAll()).thenReturn(List.of(alg, orn));
    when(services.findAll()).thenReturn(List.of(twr, bdp, orphan));
    when(agents.findAll()).thenReturn(List.of(a1, a2, a3, a4, a5));
    when(certifications.findByExpiryDateLessThanEqualOrderByExpiryDateAsc(any()))
        .thenReturn(List.of(soonAlg, soonOrn, expired));

    SupervisionReport report = service.supervision();

    assertThat(report.expiryWindowDays()).isEqualTo(WARNING_DAYS);
    // ALG, ORN, plus the unassigned bucket (has data) => 3 rows.
    assertThat(report.rows()).hasSize(3);

    SupervisionRow algRow = rowByCode(report, "ALG");
    assertThat(algRow.servicesCount()).isEqualTo(1);
    assertThat(algRow.agentsCount()).isEqualTo(2);
    assertThat(algRow.staffActive()).isEqualTo(1);
    assertThat(algRow.certificationsExpiringSoon()).isEqualTo(1);

    SupervisionRow ornRow = rowByCode(report, "ORN");
    assertThat(ornRow.servicesCount()).isEqualTo(1);
    assertThat(ornRow.agentsCount()).isEqualTo(1);
    assertThat(ornRow.certificationsExpiringSoon()).isEqualTo(1);

    SupervisionRow unassigned =
        report.rows().stream().filter(r -> r.siteId() == null).findFirst().orElseThrow();
    assertThat(unassigned.servicesCount()).isEqualTo(1);
    assertThat(unassigned.agentsCount()).isEqualTo(2);
    assertThat(unassigned.staffActive()).isEqualTo(2);
    assertThat(unassigned.certificationsExpiringSoon()).isZero();

    SupervisionRow totals = report.totals();
    assertThat(totals.servicesCount()).isEqualTo(3);
    assertThat(totals.agentsCount()).isEqualTo(5);
    assertThat(totals.staffActive()).isEqualTo(4);
    assertThat(totals.certificationsExpiringSoon()).isEqualTo(2);
  }

  @Test
  void supervisionOmitsUnassignedBucketWhenEverythingIsAttached() {
    Site alg = site("ALG");
    OrgService twr = svc("TWR", alg);

    when(sites.findAll()).thenReturn(List.of(alg));
    when(services.findAll()).thenReturn(List.of(twr));
    when(agents.findAll()).thenReturn(List.of(agent(true, twr)));
    when(certifications.findByExpiryDateLessThanEqualOrderByExpiryDateAsc(any()))
        .thenReturn(List.of());

    SupervisionReport report = service.supervision();

    assertThat(report.rows()).hasSize(1);
    assertThat(report.rows().get(0).siteId()).isNotNull();
    assertThat(report.totals().agentsCount()).isEqualTo(1);
  }

  // --- CRUD happy path ------------------------------------------------------

  @Test
  void listReturnsSitesWithServiceCounts() {
    Site alg = site("ALG");
    when(sites.findAll()).thenReturn(List.of(alg));
    when(services.countBySiteId(alg.getId())).thenReturn(4L);

    List<SiteResponse> rows = service.list();

    assertThat(rows).singleElement()
        .satisfies(r -> {
          assertThat(r.code()).isEqualTo("ALG");
          assertThat(r.servicesCount()).isEqualTo(4L);
        });
  }

  @Test
  void createPersistsAndDefaultsBlankTimezoneToUtc() {
    when(sites.existsByCode("OGX")).thenReturn(false);
    when(sites.save(any(Site.class))).thenAnswer(inv -> {
      Site s = inv.getArgument(0);
      s.setId(UUID.randomUUID());
      return s;
    });
    lenient().when(services.countBySiteId(any())).thenReturn(0L);

    SiteResponse res = service.create(
        new SiteRequest("OGX", "Hassi Messaoud", "DAUH", "Hassi Messaoud", "Algerie",
            "  ", true, 31.67, 6.14));

    assertThat(res.code()).isEqualTo("OGX");
    assertThat(res.timezone()).isEqualTo("UTC"); // blank timezone -> UTC default
  }

  // --- validation / conflict / not-found ------------------------------------

  @Test
  void createRejectsDuplicateCode() {
    when(sites.existsByCode("ALG")).thenReturn(true);

    assertThatThrownBy(() -> service.create(
        new SiteRequest("ALG", "Alger", null, null, null, null, true, null, null)))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void deleteBlockedWhileServicesStillAttached() {
    Site alg = site("ALG");
    when(sites.findById(alg.getId())).thenReturn(Optional.of(alg));
    when(services.existsBySiteId(alg.getId())).thenReturn(true);

    assertThatThrownBy(() -> service.delete(alg.getId()))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void deleteAllowedWhenNoServicesAttached() {
    Site alg = site("ALG");
    when(sites.findById(alg.getId())).thenReturn(Optional.of(alg));
    when(services.existsBySiteId(alg.getId())).thenReturn(false);

    service.delete(alg.getId()); // no exception; repository delete invoked
  }

  @Test
  void getUnknownSiteIs404() {
    UUID id = UUID.randomUUID();
    when(sites.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.get(id)).isInstanceOf(NotFoundException.class);
  }

  private static SupervisionRow rowByCode(SupervisionReport report, String code) {
    return report.rows().stream()
        .filter(r -> code.equals(r.code()))
        .findFirst()
        .orElseThrow();
  }
}
