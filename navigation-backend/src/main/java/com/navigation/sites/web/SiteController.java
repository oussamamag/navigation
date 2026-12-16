package com.navigation.sites.web;

import com.navigation.sites.service.SiteService;
import com.navigation.sites.web.SupervisionDtos.SupervisionReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Sites and multi-site supervision (SPEC §9 Phase 4). Guarded by the SITES:* permissions. */
@Tag(name = "Sites")
@RestController
@RequestMapping("/api/v1/sites")
@RequiredArgsConstructor
public class SiteController {

  private final SiteService siteService;

  @Operation(summary = "List sites")
  @GetMapping
  @PreAuthorize("hasPermission('SITES','READ')")
  public List<SiteResponse> list() {
    return siteService.list();
  }

  @Operation(summary = "Multi-site supervision roll-up (services, agents, expiring certifications)")
  @GetMapping("/supervision")
  @PreAuthorize("hasPermission('SITES','READ')")
  public SupervisionReport supervision() {
    return siteService.supervision();
  }

  @Operation(summary = "Get a site")
  @GetMapping("/{id}")
  @PreAuthorize("hasPermission('SITES','READ')")
  public SiteResponse get(@PathVariable UUID id) {
    return siteService.get(id);
  }

  @Operation(summary = "Create a site")
  @PostMapping
  @PreAuthorize("hasPermission('SITES','CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public SiteResponse create(@Valid @RequestBody SiteRequest request) {
    return siteService.create(request);
  }

  @Operation(summary = "Update a site")
  @PutMapping("/{id}")
  @PreAuthorize("hasPermission('SITES','UPDATE')")
  public SiteResponse update(@PathVariable UUID id, @Valid @RequestBody SiteRequest request) {
    return siteService.update(id, request);
  }

  @Operation(summary = "Delete a site (blocked while services are still attached)")
  @DeleteMapping("/{id}")
  @PreAuthorize("hasPermission('SITES','DELETE')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id) {
    siteService.delete(id);
  }
}
