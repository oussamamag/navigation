package com.navigation.admin.service;

import com.navigation.admin.web.AdminDtos.CategoryResponse;
import com.navigation.admin.web.AdminDtos.CertificationTypeResponse;
import com.navigation.admin.web.AdminDtos.CreateCategoryRequest;
import com.navigation.admin.web.AdminDtos.CreateCertificationTypeRequest;
import com.navigation.admin.web.AdminDtos.UpdateCategoryRequest;
import com.navigation.admin.web.AdminDtos.UpdateCertificationTypeRequest;
import com.navigation.agents.domain.CertificationType;
import com.navigation.agents.repository.CertificationTypeRepository;
import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.audit.service.DiffBuilder;
import com.navigation.audit.service.FieldChange;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.domain.DocumentCategory;
import com.navigation.documents.repository.DocumentCategoryRepository;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin CRUD on the reference-data lookups that used to be fixed once in Liquibase/seed data with
 * no way to add/edit/deactivate them from the UI (SPEC §3.11/§9.3 "paramétrage des
 * référentiels/catégories"): documentary categories and certification types.
 *
 * <p>Deliberately reuses the existing {@link DocumentCategory}/{@link CertificationType} entities
 * and repositories rather than introducing a parallel generic "category" concept — they were
 * already DB-backed, just never exposed for mutation. Deactivation only (never hard delete): both
 * tables are referenced by FK from live documents/certifications, so removing a row outright would
 * either orphan history or require a cascading data migration neither asked for nor safe to do
 * silently.
 */
@Service
@RequiredArgsConstructor
public class AdminReferenceDataService {

  private final DocumentCategoryRepository documentCategories;
  private final CertificationTypeRepository certificationTypes;
  private final AuditChangeTracker changeTracker;

  // --- document categories --------------------------------------------------------------------

  @Transactional(readOnly = true)
  public List<CategoryResponse> listDocumentCategories() {
    return documentCategories.findAll().stream()
        .sorted(Comparator.comparing(DocumentCategory::getName))
        .map(AdminReferenceDataService::toResponse)
        .toList();
  }

  @Transactional
  public CategoryResponse createDocumentCategory(CreateCategoryRequest req) {
    if (documentCategories.existsByCode(req.code())) {
      throw new ConflictException("A document category with code " + req.code() + " already exists");
    }
    DocumentCategory category = new DocumentCategory();
    category.setCode(req.code());
    category.setName(req.name());
    category.setActive(true);
    return toResponse(documentCategories.save(category));
  }

  @Transactional
  public CategoryResponse updateDocumentCategory(UUID id, UpdateCategoryRequest req) {
    DocumentCategory category = requireDocumentCategory(id);
    List<FieldChange> changes =
        new DiffBuilder().diff("name", category.getName(), req.name()).build();
    category.setName(req.name());
    CategoryResponse response = toResponse(documentCategories.save(category));
    changeTracker.stage(changes);
    return response;
  }

  @Transactional
  public CategoryResponse setDocumentCategoryActive(UUID id, boolean active) {
    DocumentCategory category = requireDocumentCategory(id);
    List<FieldChange> changes =
        new DiffBuilder().diff("active", category.isActive(), active).build();
    category.setActive(active);
    CategoryResponse response = toResponse(documentCategories.save(category));
    changeTracker.stage(changes);
    return response;
  }

  private DocumentCategory requireDocumentCategory(UUID id) {
    return documentCategories.findById(id)
        .orElseThrow(() -> new NotFoundException("Document category not found: " + id));
  }

  private static CategoryResponse toResponse(DocumentCategory c) {
    return new CategoryResponse(c.getId(), c.getCode(), c.getName(), c.isActive());
  }

  // --- certification types ----------------------------------------------------------------------

  @Transactional(readOnly = true)
  public List<CertificationTypeResponse> listCertificationTypes() {
    return certificationTypes.findAll().stream()
        .sorted(Comparator.comparing(CertificationType::getName))
        .map(AdminReferenceDataService::toResponse)
        .toList();
  }

  @Transactional
  public CertificationTypeResponse createCertificationType(CreateCertificationTypeRequest req) {
    if (certificationTypes.existsByCode(req.code())) {
      throw new ConflictException(
          "A certification type with code " + req.code() + " already exists");
    }
    CertificationType type = new CertificationType();
    type.setCode(req.code());
    type.setName(req.name());
    type.setValidityMonths(req.validityMonths());
    type.setActive(true);
    return toResponse(certificationTypes.save(type));
  }

  @Transactional
  public CertificationTypeResponse updateCertificationType(
      UUID id, UpdateCertificationTypeRequest req) {
    CertificationType type = requireCertificationType(id);
    List<FieldChange> changes = new DiffBuilder()
        .diff("name", type.getName(), req.name())
        .diff("validityMonths", type.getValidityMonths(), req.validityMonths())
        .build();
    type.setName(req.name());
    type.setValidityMonths(req.validityMonths());
    CertificationTypeResponse response = toResponse(certificationTypes.save(type));
    changeTracker.stage(changes);
    return response;
  }

  @Transactional
  public CertificationTypeResponse setCertificationTypeActive(UUID id, boolean active) {
    CertificationType type = requireCertificationType(id);
    List<FieldChange> changes = new DiffBuilder().diff("active", type.isActive(), active).build();
    type.setActive(active);
    CertificationTypeResponse response = toResponse(certificationTypes.save(type));
    changeTracker.stage(changes);
    return response;
  }

  private CertificationType requireCertificationType(UUID id) {
    return certificationTypes.findById(id)
        .orElseThrow(() -> new NotFoundException("Certification type not found: " + id));
  }

  private static CertificationTypeResponse toResponse(CertificationType t) {
    return new CertificationTypeResponse(
        t.getId(), t.getCode(), t.getName(), t.getValidityMonths(), t.isActive());
  }
}
