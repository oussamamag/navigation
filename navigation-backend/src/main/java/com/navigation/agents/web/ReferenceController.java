package com.navigation.agents.web;

import com.navigation.agents.domain.OrgService;
import com.navigation.agents.repository.CertificationTypeRepository;
import com.navigation.agents.repository.OrgServiceRepository;
import com.navigation.agents.web.ReferenceDtos.CertificationTypeResponse;
import com.navigation.agents.web.ReferenceDtos.ServiceResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only reference data for pickers (services, ACTIVE certification types). Deactivated
 * certification types (Admin module, SPEC §9.3) are deliberately excluded here — see
 * {@code com.navigation.admin.web.AdminReferenceDataController} for the full admin view/CRUD.
 */
@Tag(name = "Reference")
@RestController
@RequiredArgsConstructor
public class ReferenceController {

  private final OrgServiceRepository services;
  private final CertificationTypeRepository types;

  @Operation(summary = "List organizational services")
  @GetMapping("/api/v1/services")
  @PreAuthorize("hasPermission('AGENTS','READ')")
  public List<ServiceResponse> services() {
    return services.findAll().stream()
        .sorted(Comparator.comparing(OrgService::getCode))
        .map(s -> new ServiceResponse(s.getCode(), s.getName()))
        .toList();
  }

  @Operation(summary = "List active certification types")
  @GetMapping("/api/v1/certification-types")
  @PreAuthorize("hasPermission('AGENTS','READ')")
  public List<CertificationTypeResponse> certificationTypes() {
    return types.findAllByActiveTrueOrderByNameAsc().stream()
        .map(t -> new CertificationTypeResponse(t.getCode(), t.getName(), t.getValidityMonths()))
        .toList();
  }
}
