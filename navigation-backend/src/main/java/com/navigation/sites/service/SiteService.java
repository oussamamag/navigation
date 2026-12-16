package com.navigation.sites.service;

import com.navigation.sites.web.SiteRequest;
import com.navigation.sites.web.SiteResponse;
import com.navigation.sites.web.SupervisionDtos.SupervisionReport;
import java.util.List;
import java.util.UUID;

public interface SiteService {

  List<SiteResponse> list();

  SiteResponse get(UUID id);

  SiteResponse create(SiteRequest request);

  SiteResponse update(UUID id, SiteRequest request);

  void delete(UUID id);

  /** Per-site roll-up of services, agents and certifications approaching expiry. */
  SupervisionReport supervision();
}
