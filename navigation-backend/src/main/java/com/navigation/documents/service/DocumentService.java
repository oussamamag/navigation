package com.navigation.documents.service;

import com.navigation.documents.domain.AisType;
import com.navigation.documents.domain.ValidationState;
import com.navigation.documents.web.DocumentDtos.AccessLogEntry;
import com.navigation.documents.web.DocumentDtos.AisMetadata;
import com.navigation.documents.web.DocumentDtos.DocumentDetailResponse;
import com.navigation.documents.web.DocumentDtos.DocumentMetadataRequest;
import com.navigation.documents.web.DocumentDtos.DocumentResponse;
import com.navigation.documents.web.DocumentDtos.DocumentVersionResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

public interface DocumentService {

  /**
   * Document search (SPEC §8.6 "recherche avancée"): {@code query} matches title/description or
   * extracted document content (full text); {@code includeArchived} opts into otherwise-hidden
   * ARCHIVED documents (ignored if {@code validationState} is itself {@code ARCHIVED}); the date
   * range filters are independently optional and apply to creation date and/or the date the
   * document was published, respectively.
   */
  List<DocumentResponse> search(
      String query, String category, AisType aisType, ValidationState validationState,
      boolean includeArchived, LocalDate createdFrom, LocalDate createdTo,
      LocalDate publishedFrom, LocalDate publishedTo);

  DocumentDetailResponse get(UUID id);

  DocumentDetailResponse create(
      String title, String categoryCode, String description, Set<String> tags,
      AisMetadata ais, MultipartFile file);

  DocumentDetailResponse updateMetadata(UUID id, DocumentMetadataRequest request);

  DocumentVersionResponse addVersion(UUID id, MultipartFile file, String note);

  /** Load a version's content (latest when {@code versionNumber} is null) and record the access. */
  DownloadPayload download(UUID id, Integer versionNumber);

  /** Who accessed this document and when (SPEC §8.6/§9.4), most recent first. */
  List<AccessLogEntry> accessLog(UUID id);

  void delete(UUID id);
}
