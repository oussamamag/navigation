package com.navigation.apron.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * A timestamped apron/ramp log entry — coordination, observation, movement or incident (SPEC §8.2).
 * {@code createdAt}/{@code createdBy} (audit) provide the timestamp and author; traceable by design.
 *
 * <p>The {@code coordination*} fields are a nullable extension (cahier des charges §8.2
 * "coordination interservices") rather than a separate entity: at most one active routing exists
 * per log entry, so a few columns are simpler and still correct. {@code null} on
 * {@link #coordinationStatus} means this entry has never been routed to another service. See
 * {@code com.navigation.apron.service.ApronCoordinationService} for the state machine.
 */
@Entity
@Table(name = "apron_log")
@Getter
@Setter
public class ApronLog extends AuditableEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "category", nullable = false, length = 16)
  private ApronLogCategory category = ApronLogCategory.OBSERVATION;

  @Enumerated(EnumType.STRING)
  @Column(name = "severity", nullable = false, length = 16)
  private ApronSeverity severity = ApronSeverity.INFO;

  @Column(name = "message", nullable = false, length = 2000)
  private String message;

  /** Optional free-text link to a flight (movement/coordination context). */
  @Column(name = "flight_number", length = 16)
  private String flightNumber;

  // --- inter-service coordination routing (SPEC §8.2) ------------------------

  /** The service this entry was routed to, or {@code null} if never routed. */
  @Enumerated(EnumType.STRING)
  @Column(name = "coordination_target", length = 16)
  private CoordinationTarget coordinationTarget;

  /** Current state of the routing, or {@code null} if never routed. */
  @Enumerated(EnumType.STRING)
  @Column(name = "coordination_status", length = 16)
  private CoordinationStatus coordinationStatus;

  /** Optional note from the agent who routed the entry. */
  @Column(name = "coordination_note", length = 1000)
  private String coordinationNote;

  @Column(name = "coordination_routed_by", length = 64)
  private String coordinationRoutedBy;

  @Column(name = "coordination_routed_at")
  private Instant coordinationRoutedAt;

  /** Reason given by the receiving service when rejecting the coordination back. */
  @Column(name = "coordination_resolution_note", length = 1000)
  private String coordinationResolutionNote;

  /** Who last acted on behalf of the receiving service (acknowledge/resolve/reject). */
  @Column(name = "coordination_responded_by", length = 64)
  private String coordinationRespondedBy;

  @Column(name = "coordination_responded_at")
  private Instant coordinationRespondedAt;
}
