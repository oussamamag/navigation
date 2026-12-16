package com.navigation.documents.service;

import com.navigation.common.exception.BadRequestException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.DocumentAccessLog;
import com.navigation.documents.domain.DocumentCategory;
import com.navigation.documents.domain.DocumentVersion;
import com.navigation.documents.event.DocumentChangedEvent;
import com.navigation.documents.repository.DocumentAccessLogRepository;
import com.navigation.documents.repository.DocumentCategoryRepository;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.storage.DocumentStorage;
import com.navigation.documents.web.DocumentDtos.AccessLogEntry;
import com.navigation.documents.web.DocumentDtos.AisMetadata;
import com.navigation.documents.web.DocumentDtos.DocumentDetailResponse;
import com.navigation.documents.web.DocumentDtos.DocumentMetadataRequest;
import com.navigation.documents.web.DocumentDtos.DocumentResponse;
import com.navigation.documents.web.DocumentDtos.DocumentVersionResponse;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class DocumentServiceImpl implements DocumentService {

  private final DocumentRepository documents;
  private final DocumentCategoryRepository categories;
  private final DocumentAccessLogRepository accessLog;
  private final DocumentStorage storage;
  private final ApplicationEventPublisher events;

  @Override
  @Transactional(readOnly = true)
  public List<DocumentResponse> search(
      String query, String category, com.navigation.documents.domain.AisType aisType,
      com.navigation.documents.domain.ValidationState validationState, boolean includeArchived,
      java.time.LocalDate createdFrom, java.time.LocalDate createdTo,
      java.time.LocalDate publishedFrom, java.time.LocalDate publishedTo) {
    String q = query == null ? "" : query.trim();
    String cat = category == null ? "" : category.trim();
    // Native query (see DocumentRepository#search) — enums/nulls normalised to the same
    // "never bind a null into a text comparison" convention as the rest of this query.
    String ais = aisType == null ? "" : aisType.name();
    String state = validationState == null ? "" : validationState.name();
    return documents.search(
            q, cat, ais, state, includeArchived, createdFrom, createdTo, publishedFrom, publishedTo)
        .stream()
        // Un simple lecteur ne voit que les documents publiés (brouillons réservés aux auteurs et
        // validateurs) — même règle que l'assistant IA.
        .filter(com.navigation.security.rbac.DocumentVisibility::isVisible)
        .map(DocumentServiceImpl::toResponse).toList();
  }

  @Override
  @Transactional(readOnly = true)
  public DocumentDetailResponse get(UUID id) {
    return toDetail(require(id));
  }

  @Override
  @Transactional
  public DocumentDetailResponse create(
      String title, String categoryCode, String description, Set<String> tags,
      AisMetadata ais, MultipartFile file) {
    requireFile(file);
    Document doc = new Document();
    doc.setTitle(title);
    doc.setDescription(description);
    doc.setCategory(resolveCategory(categoryCode));
    doc.setTags(tags == null ? new LinkedHashSet<>() : new LinkedHashSet<>(tags));
    applyAis(doc, ais);
    doc.getVersions().add(newVersion(doc, file, 1, null));
    Document saved = documents.save(doc);
    events.publishEvent(DocumentChangedEvent.upsert(saved.getId()));
    return toDetail(saved);
  }

  @Override
  @Transactional
  public DocumentDetailResponse updateMetadata(UUID id, DocumentMetadataRequest request) {
    Document doc = require(id);
    doc.setTitle(request.title());
    doc.setDescription(request.description());
    doc.setCategory(resolveCategory(request.categoryCode()));
    doc.setTags(request.tags() == null ? new LinkedHashSet<>() : new LinkedHashSet<>(request.tags()));
    applyAis(doc, new AisMetadata(request.aisType(), request.reference(),
        request.effectiveDate(), request.expiryDate(), request.revision()));
    return toDetail(documents.save(doc));
  }

  @Override
  @Transactional
  public DocumentVersionResponse addVersion(UUID id, MultipartFile file, String note) {
    requireFile(file);
    Document doc = require(id);
    int next = doc.getVersions().stream().mapToInt(DocumentVersion::getVersionNumber).max().orElse(0) + 1;
    DocumentVersion version = newVersion(doc, file, next, note);
    doc.getVersions().add(version);
    documents.save(doc);
    events.publishEvent(DocumentChangedEvent.upsert(doc.getId()));
    return toVersionResponse(version);
  }

  @Override
  @Transactional
  public DownloadPayload download(UUID id, Integer versionNumber) {
    Document doc = require(id);
    DocumentVersion version = doc.getVersions().stream()
        .filter(v -> versionNumber == null || v.getVersionNumber() == versionNumber)
        .reduce((a, b) -> a.getVersionNumber() >= b.getVersionNumber() ? a : b)
        .orElseThrow(() -> new NotFoundException("No such version"));

    DocumentAccessLog entry = new DocumentAccessLog();
    entry.setDocumentId(doc.getId());
    entry.setVersionNumber(version.getVersionNumber());
    entry.setUsername(currentUser());
    entry.setAction("DOWNLOAD");
    accessLog.save(entry);

    return new DownloadPayload(
        storage.load(version.getStorageKey()),
        version.getFileName(),
        version.getContentType(),
        version.getSizeBytes());
  }

  @Override
  @Transactional(readOnly = true)
  public List<AccessLogEntry> accessLog(UUID id) {
    return accessLog.findByDocumentIdOrderByCreatedAtDesc(id).stream()
        .map(e -> new AccessLogEntry(e.getVersionNumber(), e.getUsername(), e.getAction(), e.getCreatedAt()))
        .toList();
  }

  @Override
  @Transactional
  public void delete(UUID id) {
    Document doc = require(id);
    doc.getVersions().forEach(v -> storage.delete(v.getStorageKey()));
    documents.delete(doc);
    events.publishEvent(DocumentChangedEvent.removed(id));
  }

  // --- helpers --------------------------------------------------------------

  private Document require(UUID id) {
    return documents.findById(id)
        .orElseThrow(() -> new NotFoundException("Document not found: " + id));
  }

  private DocumentCategory resolveCategory(String code) {
    DocumentCategory category = categories.findByCode(code)
        .orElseThrow(() -> new NotFoundException("Unknown category: " + code));
    if (!category.isActive()) {
      // Server-side enforcement of Admin deactivation (SPEC §9.3) — not just hidden in the
      // picker: an inactive category cannot be assigned to a NEW document, even via direct API
      // call. Existing documents already pointing at it are unaffected.
      throw new BadRequestException("Category is deactivated: " + code);
    }
    return category;
  }

  /** Copy AIS typing onto a document, validating the effective/expiry window. */
  private void applyAis(Document doc, AisMetadata ais) {
    if (ais == null) {
      doc.setAisType(com.navigation.documents.domain.AisType.OTHER);
      return;
    }
    if (ais.effectiveDate() != null && ais.expiryDate() != null
        && ais.expiryDate().isBefore(ais.effectiveDate())) {
      throw new IllegalArgumentException("expiryDate must not precede effectiveDate");
    }
    doc.setAisType(ais.typeOrDefault());
    doc.setReference(ais.reference());
    doc.setEffectiveDate(ais.effectiveDate());
    doc.setExpiryDate(ais.expiryDate());
    doc.setRevision(ais.revision());
  }

  private void requireFile(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new IllegalArgumentException("A file is required");
    }
  }

  private DocumentVersion newVersion(Document doc, MultipartFile file, int number, String note) {
    String key;
    try {
      key = storage.store(file.getInputStream(), file.getSize(), file.getContentType());
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to read upload", e);
    }
    DocumentVersion v = new DocumentVersion();
    v.setDocument(doc);
    v.setVersionNumber(number);
    v.setFileName(file.getOriginalFilename() == null ? "file" : file.getOriginalFilename());
    v.setContentType(file.getContentType());
    v.setSizeBytes(file.getSize());
    v.setStorageKey(key);
    v.setNote(note);
    return v;
  }

  private static String currentUser() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "system" : auth.getName();
  }

  private static DocumentResponse toResponse(Document d) {
    DocumentVersion latest = latest(d);
    return new DocumentResponse(
        d.getId(), d.getTitle(), d.getDescription(),
        d.getCategory().getCode(), d.getCategory().getName(),
        d.getTags(),
        d.getAisType(), d.getReference(), d.getEffectiveDate(), d.getExpiryDate(), d.getRevision(),
        d.getValidationState(),
        d.getVersions().size(),
        latest == null ? null : latest.getVersionNumber(),
        latest == null ? null : latest.getFileName(),
        d.getUpdatedAt());
  }

  private static DocumentDetailResponse toDetail(Document d) {
    return new DocumentDetailResponse(
        d.getId(), d.getTitle(), d.getDescription(),
        d.getCategory().getCode(), d.getCategory().getName(),
        d.getTags(),
        d.getAisType(), d.getReference(), d.getEffectiveDate(), d.getExpiryDate(), d.getRevision(),
        d.getValidationState(),
        d.getCreatedBy(), d.getCreatedAt(),
        d.getVersions().stream().map(DocumentServiceImpl::toVersionResponse).toList());
  }

  private static DocumentVersionResponse toVersionResponse(DocumentVersion v) {
    return new DocumentVersionResponse(
        v.getId(), v.getVersionNumber(), v.getFileName(), v.getContentType(),
        v.getSizeBytes(), v.getCreatedBy(), v.getCreatedAt(), v.getNote());
  }

  private static DocumentVersion latest(Document d) {
    return d.getVersions().stream()
        .reduce((a, b) -> a.getVersionNumber() >= b.getVersionNumber() ? a : b)
        .orElse(null);
  }
}
