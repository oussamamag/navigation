package com.navigation.integrations.web;

import com.navigation.flights.domain.FlightStatus;
import jakarta.validation.constraints.NotEmpty;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Request/response DTOs for external integrations: REST import/export + LDAP status (Phase 3E). */
public final class IntegrationDtos {

  private IntegrationDtos() {}

  /** Per-row outcome of an import. */
  public enum RowOutcome {
    /** New flight created. */
    IMPORTED,
    /** Existing flight matched by natural key and updated. */
    UPDATED,
    /** Valid but intentionally not applied (reserved; currently unused). */
    SKIPPED,
    /** Rejected — see the message for the reason. */
    FAILED
  }

  /**
   * One inbound flight record. Field-level rules are validated in the service (so a single bad row
   * is reported, not a 400 for the whole batch). Natural key = {@code flightNumber} +
   * the UTC day of {@code scheduledDeparture}.
   */
  public record FlightImportRow(
      String flightNumber,
      String airlineCode,
      String aircraftTypeCode,
      String originCode,
      String destinationCode,
      Instant scheduledDeparture,
      Instant scheduledArrival,
      Instant actualDeparture,
      Instant actualArrival,
      String runway,
      FlightStatus status,
      String remarks) {}

  /** JSON import envelope. An empty batch is a 400; individual rows are validated per-row. */
  public record FlightImportRequest(@NotEmpty(message = "rows must not be empty")
      List<FlightImportRow> rows) {}

  /** Outcome of a single row (0-based index into the submitted batch). */
  public record ImportRowResult(int row, String flightNumber, RowOutcome outcome, String message) {}

  /** Structured, idempotent-friendly import report. */
  public record ImportReport(
      int total, int imported, int updated, int skipped, int failed,
      List<ImportRowResult> results) {}

  /** Read-only LDAP/AD configuration summary — NEVER carries the manager password (SPEC §6.1). */
  public record LdapStatusResponse(
      boolean enabled,
      String url,
      String baseDn,
      String userSearchBase,
      String groupSearchBase,
      String defaultRole,
      Map<String, String> groupRoleMappings) {}
}
