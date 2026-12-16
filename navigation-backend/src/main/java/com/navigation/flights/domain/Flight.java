package com.navigation.flights.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** A flight / movement with its schedule, actual times, status and events (SPEC §8.1). */
@Entity
@Table(name = "flights")
@Getter
@Setter
public class Flight extends AuditableEntity {

  @Column(name = "flight_number", nullable = false, length = 16)
  private String flightNumber;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "airline_id", nullable = false)
  private Airline airline;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "aircraft_type_id", nullable = false)
  private AircraftType aircraftType;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "origin_id", nullable = false)
  private Airport origin;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "destination_id", nullable = false)
  private Airport destination;

  @Column(name = "scheduled_departure")
  private Instant scheduledDeparture;

  @Column(name = "scheduled_arrival")
  private Instant scheduledArrival;

  @Column(name = "actual_departure")
  private Instant actualDeparture;

  @Column(name = "actual_arrival")
  private Instant actualArrival;

  @Column(name = "runway", length = 8)
  private String runway;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 16)
  private FlightStatus status = FlightStatus.SCHEDULED;

  @Column(name = "remarks", length = 1000)
  private String remarks;

  @OneToMany(mappedBy = "flight", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("occurredAt ASC")
  private List<FlightEvent> events = new ArrayList<>();
}
