package com.navigation.flights.web;

import com.navigation.flights.domain.FlightStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Request/response DTOs for the flights (exploitation) module. */
public final class FlightDtos {

  private FlightDtos() {}

  public record ReferenceResponse(String code, String name) {}

  public record FlightRequest(
      @NotBlank @Size(max = 16) String flightNumber,
      @NotBlank String airlineCode,
      @NotBlank String aircraftTypeCode,
      @NotBlank String originCode,
      @NotBlank String destinationCode,
      Instant scheduledDeparture,
      Instant scheduledArrival,
      Instant actualDeparture,
      Instant actualArrival,
      @Size(max = 8) String runway,
      @NotNull FlightStatus status,
      @Size(max = 1000) String remarks) {}

  public record FlightResponse(
      UUID id,
      String flightNumber,
      String airlineCode,
      String airlineName,
      String aircraftTypeCode,
      String originCode,
      String destinationCode,
      Instant scheduledDeparture,
      Instant scheduledArrival,
      Instant actualDeparture,
      Instant actualArrival,
      String runway,
      FlightStatus status) {}

  public record FlightEventResponse(
      UUID id, String eventType, String description, Instant occurredAt, String recordedBy) {}

  public record FlightDetailResponse(
      FlightResponse flight, String remarks, List<FlightEventResponse> events) {}

  public record FlightEventRequest(
      @NotBlank @Size(max = 32) String eventType, @Size(max = 1000) String description) {}

  public record StatusChangeRequest(@NotNull FlightStatus status, @Size(max = 1000) String note) {}

  /** Paged wrapper (avoids serializing Spring's Page). */
  public record FlightPage(List<FlightResponse> content, long total, int page, int size) {}
}
