package com.navigation.flights.repository;

import com.navigation.flights.domain.Flight;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface FlightRepository
    extends JpaRepository<Flight, UUID>, JpaSpecificationExecutor<Flight> {

  /**
   * Natural-key lookup for idempotent import (Phase 3E): a flight is identified by its number and
   * the UTC day of its scheduled departure. The window is half-open {@code [start, endExclusive)}.
   */
  Optional<Flight> findFirstByFlightNumberAndScheduledDepartureGreaterThanEqualAndScheduledDepartureLessThan(
      String flightNumber, Instant start, Instant endExclusive);
}
