package com.navigation.admin.web;

import com.navigation.admin.service.AdminReferenceDataService;
import com.navigation.admin.web.AdminDtos.CategoryResponse;
import com.navigation.admin.web.AdminDtos.CertificationTypeResponse;
import com.navigation.admin.web.AdminDtos.CreateCategoryRequest;
import com.navigation.admin.web.AdminDtos.CreateCertificationTypeRequest;
import com.navigation.admin.web.AdminDtos.UpdateCategoryRequest;
import com.navigation.admin.web.AdminDtos.UpdateCertificationTypeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administration — reference-data / categories CRUD (SPEC §3.11/§9.3 "paramétrage des
 * référentiels/catégories" and "gestion des types documentaires").
 *
 * <p><b>Scope note on "types documentaires".</b> This codebase has two distinct documentary
 * concepts: {@code DocumentCategory} (free-form admin-managed lookup — AIP/SUP/AIC/CIRCULAIRE/
 * NOTE/PROCEDURE/QUALITE/PROJET/…, managed below) and {@code AisType} (a fixed Java enum —
 * AIP/SUP/AIC/NOTE/PROCEDURE/CIRCULAR/QUALITY/OTHER — hard-wired via {@code @Enumerated(STRING)}
 * into AIS expiry/revision alert generation and document search filters in
 * {@code com.navigation.documents}). The cahier des charges' "types documentaires" requirement is
 * satisfied by the category CRUD below; {@code AisType} was deliberately NOT converted to a
 * DB-editable table in this slice — see the builder's final report for why that would be a
 * riskier, separately-scoped change.
 *
 * <p><b>RBAC (SPEC §8/§9.3).</b> Administration is ADMIN-only. Reads need {@code ADMIN:READ},
 * create needs {@code ADMIN:CREATE}, update/(de)activate need {@code ADMIN:UPDATE}. No other role
 * is granted these permissions (0025-admin.xml) — only the ADMIN role's global {@code *} wildcard
 * satisfies them.
 */
@Tag(name = "Admin")
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminReferenceDataController {

  private final AdminReferenceDataService service;

  // --- document categories --------------------------------------------------------------------

  @Operation(summary = "List all document categories, including deactivated ones")
  @GetMapping("/document-categories")
  @PreAuthorize("hasPermission('ADMIN','READ')")
  public List<CategoryResponse> listDocumentCategories() {
    return service.listDocumentCategories();
  }

  @Operation(summary = "Create a document category")
  @PostMapping("/document-categories")
  @PreAuthorize("hasPermission('ADMIN','CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public CategoryResponse createDocumentCategory(@Valid @RequestBody CreateCategoryRequest req) {
    return service.createDocumentCategory(req);
  }

  @Operation(summary = "Rename a document category")
  @PutMapping("/document-categories/{id}")
  @PreAuthorize("hasPermission('ADMIN','UPDATE')")
  public CategoryResponse updateDocumentCategory(
      @PathVariable UUID id, @Valid @RequestBody UpdateCategoryRequest req) {
    return service.updateDocumentCategory(id, req);
  }

  @Operation(summary = "Deactivate a document category (soft-disable; never hard-deleted)")
  @PutMapping("/document-categories/{id}/deactivate")
  @PreAuthorize("hasPermission('ADMIN','UPDATE')")
  public CategoryResponse deactivateDocumentCategory(@PathVariable UUID id) {
    return service.setDocumentCategoryActive(id, false);
  }

  @Operation(summary = "Reactivate a previously deactivated document category")
  @PutMapping("/document-categories/{id}/reactivate")
  @PreAuthorize("hasPermission('ADMIN','UPDATE')")
  public CategoryResponse reactivateDocumentCategory(@PathVariable UUID id) {
    return service.setDocumentCategoryActive(id, true);
  }

  // --- certification types ----------------------------------------------------------------------

  @Operation(summary = "List all certification types, including deactivated ones")
  @GetMapping("/certification-types")
  @PreAuthorize("hasPermission('ADMIN','READ')")
  public List<CertificationTypeResponse> listCertificationTypes() {
    return service.listCertificationTypes();
  }

  @Operation(summary = "Create a certification type")
  @PostMapping("/certification-types")
  @PreAuthorize("hasPermission('ADMIN','CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public CertificationTypeResponse createCertificationType(
      @Valid @RequestBody CreateCertificationTypeRequest req) {
    return service.createCertificationType(req);
  }

  @Operation(summary = "Rename / adjust the validity period of a certification type")
  @PutMapping("/certification-types/{id}")
  @PreAuthorize("hasPermission('ADMIN','UPDATE')")
  public CertificationTypeResponse updateCertificationType(
      @PathVariable UUID id, @Valid @RequestBody UpdateCertificationTypeRequest req) {
    return service.updateCertificationType(id, req);
  }

  @Operation(summary = "Deactivate a certification type (soft-disable; never hard-deleted)")
  @PutMapping("/certification-types/{id}/deactivate")
  @PreAuthorize("hasPermission('ADMIN','UPDATE')")
  public CertificationTypeResponse deactivateCertificationType(@PathVariable UUID id) {
    return service.setCertificationTypeActive(id, false);
  }

  @Operation(summary = "Reactivate a previously deactivated certification type")
  @PutMapping("/certification-types/{id}/reactivate")
  @PreAuthorize("hasPermission('ADMIN','UPDATE')")
  public CertificationTypeResponse reactivateCertificationType(@PathVariable UUID id) {
    return service.setCertificationTypeActive(id, true);
  }
}
