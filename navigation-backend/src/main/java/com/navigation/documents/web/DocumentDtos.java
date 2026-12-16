package com.navigation.documents.web;

import com.navigation.documents.domain.AisType;
import com.navigation.documents.domain.ValidationState;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Request/response DTOs for the document (GED) module. */
public final class DocumentDtos {

  private DocumentDtos() {}

  public record CategoryResponse(String code, String name) {}

  /** SPEC §8.6/§9.4 "historique des accès" — who downloaded which version, and when. */
  public record AccessLogEntry(
      Integer versionNumber, String username, String action, Instant occurredAt) {}

  /** AIS typing fields, bundled so multipart upload and JSON update share one shape. */
  public record AisMetadata(
      AisType aisType, String reference, LocalDate effectiveDate, LocalDate expiryDate,
      String revision) {

    public AisType typeOrDefault() {
      return aisType == null ? AisType.OTHER : aisType;
    }
  }

  public record DocumentVersionResponse(
      UUID id,
      int versionNumber,
      String fileName,
      String contentType,
      long sizeBytes,
      String uploadedBy,
      Instant uploadedAt,
      String note) {}

  /** List row. */
  public record DocumentResponse(
      UUID id,
      String title,
      String description,
      String categoryCode,
      String categoryName,
      Set<String> tags,
      AisType aisType,
      String reference,
      LocalDate effectiveDate,
      LocalDate expiryDate,
      String revision,
      ValidationState validationState,
      int versionCount,
      Integer latestVersion,
      String latestFileName,
      Instant updatedAt) {}

  /** Full view with version history. */
  public record DocumentDetailResponse(
      UUID id,
      String title,
      String description,
      String categoryCode,
      String categoryName,
      Set<String> tags,
      AisType aisType,
      String reference,
      LocalDate effectiveDate,
      LocalDate expiryDate,
      String revision,
      ValidationState validationState,
      String createdBy,
      Instant createdAt,
      List<DocumentVersionResponse> versions) {}

  /**
   * Metadata-only update (title/category/description/tags + AIS typing); content is versioned
   * separately. A null {@code aisType} is normalised to {@link AisType#OTHER} by the service.
   */
  public record DocumentMetadataRequest(
      @NotBlank @Size(max = 200) String title,
      @NotBlank String categoryCode,
      @Size(max = 1000) String description,
      Set<String> tags,
      AisType aisType,
      @Size(max = 120) String reference,
      LocalDate effectiveDate,
      LocalDate expiryDate,
      @Size(max = 32) String revision) {}
}
