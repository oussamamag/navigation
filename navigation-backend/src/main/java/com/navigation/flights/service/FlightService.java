package com.navigation.flights.service;

import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.web.FlightDtos.FlightDetailResponse;
import com.navigation.flights.web.FlightDtos.FlightEventRequest;
import com.navigation.flights.web.FlightDtos.FlightEventResponse;
import com.navigation.flights.web.FlightDtos.FlightPage;
import com.navigation.flights.web.FlightDtos.FlightRequest;
import com.navigation.flights.web.FlightDtos.FlightResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface FlightService {

  FlightPage search(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to, int page, int size);

  FlightDetailResponse get(UUID id);

  FlightDetailResponse create(FlightRequest request);

  FlightDetailResponse update(UUID id, FlightRequest request);

  FlightDetailResponse changeStatus(UUID id, FlightStatus status, String note);

  FlightEventResponse addEvent(UUID id, FlightEventRequest request);

  void delete(UUID id);

  String exportCsv(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to);

  byte[] exportPdf(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to);

  byte[] exportExcel(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to);

  /** Matching flights as response rows (for third-party JSON export, Phase 3E). */
  List<FlightResponse> exportRows(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to);
}
