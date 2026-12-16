package com.navigation.flights.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** A logged operational event on a flight (status change, observation, incident — SPEC §8.1). */
@Entity
@Table(name = "flight_events")
@Getter
@Setter
public class FlightEvent extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "flight_id", nullable = false)
  private Flight flight;

  @Column(name = "event_type", nullable = false, length = 32)
  private String eventType;

  @Column(name = "description", length = 1000)
  private String description;

  @Column(name = "occurred_at", nullable = false)
  private Instant occurredAt;

  @Column(name = "recorded_by", length = 64)
  private String recordedBy;
}
