package com.navigation.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.navigation.admin.web.AdminDtos.CreateCategoryRequest;
import com.navigation.admin.web.AdminDtos.CreateCertificationTypeRequest;
import com.navigation.admin.web.AdminDtos.UpdateCategoryRequest;
import com.navigation.admin.web.AdminDtos.UpdateCertificationTypeRequest;
import com.navigation.agents.domain.CertificationType;
import com.navigation.agents.repository.CertificationTypeRepository;
import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.audit.service.FieldChange;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.domain.DocumentCategory;
import com.navigation.documents.repository.DocumentCategoryRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Covers the reference-data CRUD that closes the "paramétrage des référentiels/catégories" gap
 * (SPEC §3.11/§9.3): create with unique code, rename, deactivate/reactivate (never hard-delete),
 * the 404/409 failure paths, and the before/after audit diff staged on update (SPEC §9.4).
 */
@ExtendWith(MockitoExtension.class)
class AdminReferenceDataServiceTest {

  @Mock private DocumentCategoryRepository documentCategories;
  @Mock private CertificationTypeRepository certificationTypes;

  private AuditChangeTracker changeTracker;
  private AdminReferenceDataService service;

  @BeforeEach
  void setUp() {
    changeTracker = new AuditChangeTracker();
    service = new AdminReferenceDataService(documentCategories, certificationTypes, changeTracker);
    lenient().when(documentCategories.save(any(DocumentCategory.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    lenient().when(certificationTypes.save(any(CertificationType.class)))
        .thenAnswer(inv -> inv.getArgument(0));
  }

  // --- document categories --------------------------------------------------------------------

  @Test
  void createDocumentCategorySucceedsWithNewCode() {
    when(documentCategories.existsByCode("CIRCULAR")).thenReturn(false);

    var res = service.createDocumentCategory(new CreateCategoryRequest("CIRCULAR", "Circulaire"));

    assertThat(res.code()).isEqualTo("CIRCULAR");
    assertThat(res.name()).isEqualTo("Circulaire");
    assertThat(res.active()).isTrue();
  }

  @Test
  void createDocumentCategoryWithDuplicateCodeIsConflict() {
    when(documentCategories.existsByCode("AIP")).thenReturn(true);

    assertThatThrownBy(() -> service.createDocumentCategory(new CreateCategoryRequest("AIP", "x")))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void updateDocumentCategoryRenamesIt() {
    DocumentCategory existing = category("AIP", "AIP");
    when(documentCategories.findById(existing.getId())).thenReturn(Optional.of(existing));

    var res = service.updateDocumentCategory(existing.getId(), new UpdateCategoryRequest("AIP renamed"));

    assertThat(res.name()).isEqualTo("AIP renamed");
    assertThat(res.code()).isEqualTo("AIP"); // code is immutable via update

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).hasSize(1);
    assertThat(staged.get(0).field()).isEqualTo("name");
    assertThat(staged.get(0).oldValue()).isEqualTo("AIP");
    assertThat(staged.get(0).newValue()).isEqualTo("AIP renamed");
  }

  @Test
  void updateDocumentCategoryWithSameNameStagesNothing() {
    DocumentCategory existing = category("AIP", "AIP");
    when(documentCategories.findById(existing.getId())).thenReturn(Optional.of(existing));

    service.updateDocumentCategory(existing.getId(), new UpdateCategoryRequest("AIP"));

    assertThat(changeTracker.drainAndClear()).isEmpty();
  }

  @Test
  void updatingUnknownDocumentCategoryIs404() {
    UUID id = UUID.randomUUID();
    when(documentCategories.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.updateDocumentCategory(id, new UpdateCategoryRequest("x")))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void deactivateThenReactivateDocumentCategoryTogglesFlagWithoutDeleting() {
    DocumentCategory existing = category("QUALITE", "Document qualité");
    when(documentCategories.findById(existing.getId())).thenReturn(Optional.of(existing));

    var deactivated = service.setDocumentCategoryActive(existing.getId(), false);
    assertThat(deactivated.active()).isFalse();
    List<FieldChange> deactivation = changeTracker.drainAndClear();
    assertThat(deactivation).hasSize(1);
    assertThat(deactivation.get(0).oldValue()).isEqualTo("true");
    assertThat(deactivation.get(0).newValue()).isEqualTo("false");

    var reactivated = service.setDocumentCategoryActive(existing.getId(), true);
    assertThat(reactivated.active()).isTrue();
    assertThat(changeTracker.drainAndClear()).hasSize(1);
  }

  // --- certification types ----------------------------------------------------------------------

  @Test
  void createCertificationTypeSucceedsWithNewCode() {
    when(certificationTypes.existsByCode("SNOW")).thenReturn(false);

    var res = service.createCertificationType(
        new CreateCertificationTypeRequest("SNOW", "Qualification neige", 12));

    assertThat(res.code()).isEqualTo("SNOW");
    assertThat(res.validityMonths()).isEqualTo(12);
    assertThat(res.active()).isTrue();
  }

  @Test
  void createCertificationTypeWithDuplicateCodeIsConflict() {
    when(certificationTypes.existsByCode("MEDICAL")).thenReturn(true);

    assertThatThrownBy(() -> service.createCertificationType(
        new CreateCertificationTypeRequest("MEDICAL", "x", 12)))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void updateCertificationTypeChangesNameAndValidity() {
    CertificationType existing = certType("MEDICAL", "Aptitude médicale", 12);
    when(certificationTypes.findById(existing.getId())).thenReturn(Optional.of(existing));

    var res = service.updateCertificationType(
        existing.getId(), new UpdateCertificationTypeRequest("Aptitude médicale (révisée)", 24));

    assertThat(res.name()).isEqualTo("Aptitude médicale (révisée)");
    assertThat(res.validityMonths()).isEqualTo(24);

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).extracting(FieldChange::field)
        .containsExactlyInAnyOrder("name", "validityMonths");
  }

  @Test
  void updateCertificationTypeWithUnchangedValuesStagesNothing() {
    CertificationType existing = certType("MEDICAL", "Aptitude médicale", 12);
    when(certificationTypes.findById(existing.getId())).thenReturn(Optional.of(existing));

    service.updateCertificationType(
        existing.getId(), new UpdateCertificationTypeRequest("Aptitude médicale", 12));

    assertThat(changeTracker.drainAndClear()).isEmpty();
  }

  @Test
  void deactivatingUnknownCertificationTypeIs404() {
    UUID id = UUID.randomUUID();
    when(certificationTypes.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.setCertificationTypeActive(id, false))
        .isInstanceOf(NotFoundException.class);
  }

  // --- helpers ---------------------------------------------------------------------------------

  private static DocumentCategory category(String code, String name) {
    DocumentCategory c = new DocumentCategory();
    c.setId(UUID.randomUUID());
    c.setCode(code);
    c.setName(name);
    c.setActive(true);
    return c;
  }

  private static CertificationType certType(String code, String name, Integer validityMonths) {
    CertificationType t = new CertificationType();
    t.setId(UUID.randomUUID());
    t.setCode(code);
    t.setName(name);
    t.setValidityMonths(validityMonths);
    t.setActive(true);
    return t;
  }
}
