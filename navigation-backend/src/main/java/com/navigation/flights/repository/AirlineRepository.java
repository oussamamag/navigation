package com.navigation.flights.repository;

import com.navigation.flights.domain.Airline;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AirlineRepository extends JpaRepository<Airline, UUID> {
  Optional<Airline> findByCode(String code);
}
