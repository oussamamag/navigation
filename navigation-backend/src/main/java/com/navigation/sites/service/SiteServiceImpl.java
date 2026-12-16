package com.navigation.sites.service;

import com.navigation.agents.domain.Agent;
import com.navigation.agents.domain.Certification;
import com.navigation.agents.domain.ExpiryStatus;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Sites CRUD plus the multi-site supervision roll-up (Phase 4.1). The roll-up aggregates
 * agents -> services -> sites in-memory (fine for MVP volumes, per the {@code StatisticsService}
 * precedent); a service with no site groups under a synthetic "unassigned" bucket.
 */
@Service
@RequiredArgsConstructor
public class SiteServiceImpl implements SiteService {

  private final SiteRepository sites;
  private final OrgServiceRepository services;
  private final AgentRepository agents;
  private final CertificationRepository certifications;

  @Value("${navigation.certifications.expiry-warning-days:30}")
  private int warningDays;

  // --- CRUD -----------------------------------------------------------------

  @Override
  @Transactional(readOnly = true)
  public List<SiteResponse> list() {
    return sites.findAll().stream()
        .sorted(Comparator.comparing(Site::getCode))
        .map(this::toResponse)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public SiteResponse get(UUID id) {
    return toResponse(require(id));
  }

  @Override
  @Transactional
  public SiteResponse create(SiteRequest request) {
    if (sites.existsByCode(request.code())) {
      throw new ConflictException("Site code already exists: " + request.code());
    }
    Site site = new Site();
    apply(site, request);
    return toResponse(sites.save(site));
  }

  @Override
  @Transactional
  public SiteResponse update(UUID id, SiteRequest request) {
    Site site = require(id);
    if (!site.getCode().equals(request.code()) && sites.existsByCode(request.code())) {
      throw new ConflictException("Site code already exists: " + request.code());
    }
    apply(site, request);
    return toResponse(sites.save(site));
  }

  @Override
  @Transactional
  public void delete(UUID id) {
    Site site = require(id);
    if (services.existsBySiteId(id)) {
      throw new ConflictException(
          "Site still has services attached; reassign them before deleting: " + site.getCode());
    }
    sites.delete(site);
  }

  // --- Supervision roll-up --------------------------------------------------

  @Override
  @Transactional(readOnly = true)
  public SupervisionReport supervision() {
    LocalDate today = LocalDate.now();
    LocalDate cutoff = today.plusDays(warningDays);

    // Accumulator keyed by site id; the null key is the "unassigned" bucket.
    Map<UUID, Acc> acc = new HashMap<>();
    sites.findAll().forEach(s -> acc.put(s.getId(), new Acc()));

    for (OrgService svc : services.findAll()) {
      acc.computeIfAbsent(siteIdOf(svc), k -> new Acc()).services++;
    }
    for (Agent agent : agents.findAll()) {
      Acc a = acc.computeIfAbsent(siteIdOf(agent.getService()), k -> new Acc());
      a.agents++;
      if (agent.isActive()) {
        a.staffActive++;
      }
    }
    for (Certification cert : certifications.findByExpiryDateLessThanEqualOrderByExpiryDateAsc(cutoff)) {
      if (ExpiryStatus.of(cert.getExpiryDate(), today, warningDays) == ExpiryStatus.EXPIRING_SOON) {
        acc.computeIfAbsent(siteIdOf(cert.getAgent().getService()), k -> new Acc()).expiring++;
      }
    }

    List<SupervisionRow> rows = new ArrayList<>();
    sites.findAll().stream()
        .sorted(Comparator.comparing(Site::getCode))
        .forEach(s -> rows.add(row(s, acc.getOrDefault(s.getId(), new Acc()))));

    Acc unassigned = acc.get(null);
    if (unassigned != null && unassigned.hasData()) {
      rows.add(new SupervisionRow(null, null, "Non rattaché", true,
          unassigned.services, unassigned.agents, unassigned.staffActive, unassigned.expiring));
    }

    return new SupervisionReport(rows, totals(rows), warningDays, Instant.now());
  }

  // --- helpers --------------------------------------------------------------

  private Site require(UUID id) {
    return sites.findById(id).orElseThrow(() -> new NotFoundException("Site not found: " + id));
  }

  private static UUID siteIdOf(OrgService svc) {
    return svc == null || svc.getSite() == null ? null : svc.getSite().getId();
  }

  private void apply(Site site, SiteRequest r) {
    site.setCode(r.code());
    site.setName(r.name());
    site.setIcaoCode(r.icaoCode());
    site.setCity(r.city());
    site.setCountry(r.country());
    site.setTimezone(StringUtils.hasText(r.timezone()) ? r.timezone() : "UTC");
    site.setActive(r.active());
    site.setLatitude(r.latitude());
    site.setLongitude(r.longitude());
  }

  private SiteResponse toResponse(Site s) {
    return new SiteResponse(
        s.getId(), s.getCode(), s.getName(), s.getIcaoCode(), s.getCity(), s.getCountry(),
        s.getTimezone(), s.isActive(), s.getLatitude(), s.getLongitude(),
        services.countBySiteId(s.getId()));
  }

  private static SupervisionRow row(Site s, Acc a) {
    return new SupervisionRow(s.getId(), s.getCode(), s.getName(), s.isActive(),
        a.services, a.agents, a.staffActive, a.expiring);
  }

  private static SupervisionRow totals(List<SupervisionRow> rows) {
    long svc = 0;
    long agt = 0;
    long active = 0;
    long expiring = 0;
    for (SupervisionRow r : rows) {
      svc += r.servicesCount();
      agt += r.agentsCount();
      active += r.staffActive();
      expiring += r.certificationsExpiringSoon();
    }
    return new SupervisionRow(null, "TOTAL", "Tous les sites", true, svc, agt, active, expiring);
  }

  /** Mutable per-site accumulator used only during aggregation. */
  private static final class Acc {
    private long services;
    private long agents;
    private long staffActive;
    private long expiring;

    private boolean hasData() {
      return services > 0 || agents > 0 || expiring > 0;
    }
  }
}
