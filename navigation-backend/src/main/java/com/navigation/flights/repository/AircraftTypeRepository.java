package com.navigation.flights.repository;

import com.navigation.flights.domain.AircraftType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AircraftTypeRepository extends JpaRepository<AircraftType, UUID> {
  Optional<AircraftType> findByCode(String code);
}
