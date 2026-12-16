package com.navigation.apron.web;

import com.navigation.apron.domain.ApronLogCategory;
import com.navigation.apron.domain.ApronSeverity;
import com.navigation.apron.domain.CoordinationStatus;
import com.navigation.apron.domain.CoordinationTarget;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ApronDtos {

  private ApronDtos() {}

  public record ApronLogRequest(
      @NotNull ApronLogCategory category,
      ApronSeverity severity,
      @NotBlank @Size(max = 2000) String message,
      @Size(max = 16) String flightNumber) {}

  /** Coordination fields are {@code null} unless this entry has been routed (SPEC §8.2). */
  public record ApronLogResponse(
      UUID id,
      ApronLogCategory category,
      ApronSeverity severity,
      String message,
      String flightNumber,
      String loggedBy,
      Instant occurredAt,
      CoordinationTarget coordinationTarget,
      CoordinationStatus coordinationStatus,
      String coordinationNote,
      String coordinationRoutedBy,
      Instant coordinationRoutedAt,
      String coordinationResolutionNote,
      String coordinationRespondedBy,
      Instant coordinationRespondedAt) {}

  public record ApronLogPage(List<ApronLogResponse> content, long total, int page, int size) {}

  /**
   * The same movements-count + log-entries data behind the CSV/PDF/Excel daily report (SPEC §8.2),
   * exposed as a DTO so {@code com.navigation.ai} can ground a narrative draft in it without
   * reaching into {@code ApronService}'s internals or re-querying the data itself.
   */
  public record ApronDailyReportData(LocalDate day, long movements, List<ApronLogResponse> entries) {}
}
