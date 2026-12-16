package com.navigation.flights.web;

import com.navigation.flights.domain.AircraftType;
import com.navigation.flights.domain.Airline;
import com.navigation.flights.domain.Airport;
import com.navigation.flights.repository.AircraftTypeRepository;
import com.navigation.flights.repository.AirlineRepository;
import com.navigation.flights.repository.AirportRepository;
import com.navigation.flights.web.FlightDtos.ReferenceResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only reference data for the flights pickers (airlines, aircraft types, airports). */
@Tag(name = "Flights")
@RestController
@RequiredArgsConstructor
public class FlightReferenceController {

  private final AirlineRepository airlines;
  private final AircraftTypeRepository aircraftTypes;
  private final AirportRepository airports;

  @Operation(summary = "List airlines")
  @GetMapping("/api/v1/airlines")
  @PreAuthorize("hasPermission('FLIGHTS','READ')")
  public List<ReferenceResponse> airlines() {
    return airlines.findAll().stream()
        .sorted(Comparator.comparing(Airline::getCode))
        .map(a -> new ReferenceResponse(a.getCode(), a.getName()))
        .toList();
  }

  @Operation(summary = "List aircraft types")
  @GetMapping("/api/v1/aircraft-types")
  @PreAuthorize("hasPermission('FLIGHTS','READ')")
  public List<ReferenceResponse> aircraftTypes() {
    return aircraftTypes.findAll().stream()
        .sorted(Comparator.comparing(AircraftType::getCode))
        .map(t -> new ReferenceResponse(t.getCode(), t.getName()))
        .toList();
  }

  @Operation(summary = "List airports")
  @GetMapping("/api/v1/airports")
  @PreAuthorize("hasPermission('FLIGHTS','READ')")
  public List<ReferenceResponse> airports() {
    return airports.findAll().stream()
        .sorted(Comparator.comparing(Airport::getCode))
        .map(a -> new ReferenceResponse(a.getCode(), a.getName()))
        .toList();
  }
}
