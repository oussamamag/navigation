package com.navigation.documents.web;

import com.navigation.documents.domain.AisType;
import com.navigation.documents.domain.DistributionTargetType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Request/response DTOs for AIS distribution and read receipts (SPEC §3.5). */
public final class AisDtos {

  private AisDtos() {}

  /** One recipient of a distribution. */
  public record DistributeTarget(
      @NotNull DistributionTargetType targetType,
      @NotBlank @Size(max = 64) String targetRef) {}

  /** Distribute a document to one or more roles / services / users. */
  public record DistributeRequest(
      @NotEmpty List<@Valid DistributeTarget> targets,
      @Size(max = 500) String note) {}

  public record DistributionResponse(
      UUID id,
      UUID documentId,
      DistributionTargetType targetType,
      String targetRef,
      String distributedBy,
      Instant distributedAt,
      String note) {}

  /** A row in a user's AIS inbox — the document plus this user's read state. */
  public record InboxItem(
      UUID documentId,
      String title,
      String categoryCode,
      AisType aisType,
      String reference,
      LocalDate effectiveDate,
      LocalDate expiryDate,
      String revision,
      Instant updatedAt,
      boolean read,
      Instant readAt) {}

  /** Read state of a single expected recipient. */
  public record RecipientStatus(String userLogin, boolean read, Instant readAt) {}

  /** Who has / hasn't read a document among its distribution targets. */
  public record ReceiptStatusResponse(
      UUID documentId,
      String title,
      int expectedCount,
      int readCount,
      List<RecipientStatus> recipients,
      List<DistributionResponse> distributions,
      List<String> unresolvedServiceTargets) {}
}
