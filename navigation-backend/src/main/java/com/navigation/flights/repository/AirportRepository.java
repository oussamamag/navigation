package com.navigation.flights.repository;

import com.navigation.flights.domain.Airport;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AirportRepository extends JpaRepository<Airport, UUID> {
  Optional<Airport> findByCode(String code);
}
