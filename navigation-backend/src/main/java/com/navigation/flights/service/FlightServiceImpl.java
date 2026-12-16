package com.navigation.flights.service;

import com.navigation.common.exception.BadRequestException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.flights.domain.AircraftType;
import com.navigation.flights.domain.Airline;
import com.navigation.flights.domain.Airport;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightEvent;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.AircraftTypeRepository;
import com.navigation.flights.repository.AirlineRepository;
import com.navigation.flights.repository.AirportRepository;
import com.navigation.flights.repository.FlightRepository;
import com.navigation.flights.web.FlightDtos.FlightDetailResponse;
import com.navigation.flights.web.FlightDtos.FlightEventRequest;
import com.navigation.flights.web.FlightDtos.FlightEventResponse;
import com.navigation.flights.web.FlightDtos.FlightPage;
import com.navigation.flights.web.FlightDtos.FlightRequest;
import com.navigation.flights.web.FlightDtos.FlightResponse;
import com.navigation.common.export.TabularExport;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class FlightServiceImpl implements FlightService {

  private final FlightRepository flights;
  private final AirlineRepository airlines;
  private final AircraftTypeRepository aircraftTypes;
  private final AirportRepository airports;

  // --- Queries --------------------------------------------------------------

  @Override
  @Transactional(readOnly = true)
  public FlightPage search(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to, int page, int size) {
    var pageable = PageRequest.of(page, size,
        Sort.by(Sort.Direction.DESC, "scheduledDeparture"));
    Page<Flight> result = flights.findAll(spec(flightNumber, status, airlineCode, from, to), pageable);
    return new FlightPage(
        result.getContent().stream().map(FlightServiceImpl::toResponse).toList(),
        result.getTotalElements(), page, size);
  }

  @Override
  @Transactional(readOnly = true)
  public FlightDetailResponse get(UUID id) {
    return toDetail(require(id));
  }

  @Override
  @Transactional(readOnly = true)
  public String exportCsv(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to) {
    List<Flight> rows = flights.findAll(spec(flightNumber, status, airlineCode, from, to),
        Sort.by(Sort.Direction.DESC, "scheduledDeparture"));
    StringBuilder sb = new StringBuilder(
        "flight_number,airline,aircraft_type,origin,destination,"
            + "scheduled_departure,scheduled_arrival,actual_departure,actual_arrival,"
            + "runway,status\n");
    for (Flight f : rows) {
      sb.append(csv(f.getFlightNumber())).append(',')
          .append(csv(f.getAirline().getCode())).append(',')
          .append(csv(f.getAircraftType().getCode())).append(',')
          .append(csv(f.getOrigin().getCode())).append(',')
          .append(csv(f.getDestination().getCode())).append(',')
          .append(csv(f.getScheduledDeparture())).append(',')
          .append(csv(f.getScheduledArrival())).append(',')
          .append(csv(f.getActualDeparture())).append(',')
          .append(csv(f.getActualArrival())).append(',')
          .append(csv(f.getRunway())).append(',')
          .append(f.getStatus()).append('\n');
    }
    return sb.toString();
  }

  private static final List<String> EXPORT_HEADERS = List.of(
      "flight_number", "airline", "aircraft_type", "origin", "destination",
      "scheduled_departure", "scheduled_arrival", "actual_departure", "actual_arrival",
      "runway", "status");

  @Override
  @Transactional(readOnly = true)
  public byte[] exportPdf(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to) {
    return TabularExport.toPdf("Export des vols", EXPORT_HEADERS,
        exportRowsAsTable(flightNumber, status, airlineCode, from, to));
  }

  @Override
  @Transactional(readOnly = true)
  public byte[] exportExcel(String flightNumber, FlightStatus status, String airlineCode,
      Instant from, Instant to) {
    return TabularExport.toExcel("Export des vols", EXPORT_HEADERS,
        exportRowsAsTable(flightNumber, status, airlineCode, from, to));
  }

  private List<List<String>> exportRowsAsTable(String flightNumber, FlightStatus status,
      String airlineCode, Instant from, Instant to) {
    List<Flight> rows = flights.findAll(spec(flightNumber, status, airlineCode, from, to),
        Sort.by(Sort.Direction.DESC, "scheduledDeparture"));
    List<List<String>> out = new ArrayList<>();
    for (Flight f : rows) {
      out.add(List.of(
          str(f.getFlightNumber()), str(f.getAirline().getCode()), str(f.getAircraftType().getCode()),
          str(f.getOrigin().getCode()), str(f.getDestination().getCode()),
          str(f.getScheduledDeparture()), str(f.getScheduledArrival()),
          str(f.getActualDeparture()), str(f.getActualArrival()),
          str(f.getRunway()), f.getStatus().name()));
    }
    return out;
  }

  private static String str(Object value) {
    return value == null ? "" : value.toString();
  }

  @Override
  @Transactional(readOnly = true)
  public List<FlightResponse> exportRows(String flightNumber, FlightStatus status,
      String airlineCode, Instant from, Instant to) {
    return flights.findAll(spec(flightNumber, status, airlineCode, from, to),
            Sort.by(Sort.Direction.DESC, "scheduledDeparture"))
        .stream().map(FlightServiceImpl::toResponse).toList();
  }

  // --- Commands -------------------------------------------------------------

  @Override
  @Transactional
  public FlightDetailResponse create(FlightRequest r) {
    Flight flight = new Flight();
    apply(flight, r);
    return toDetail(flights.save(flight));
  }

  @Override
  @Transactional
  public FlightDetailResponse update(UUID id, FlightRequest r) {
    Flight flight = require(id);
    apply(flight, r);
    return toDetail(flights.save(flight));
  }

  @Override
  @Transactional
  public FlightDetailResponse changeStatus(UUID id, FlightStatus status, String note) {
    Flight flight = require(id);
    FlightStatus previous = flight.getStatus();
    flight.setStatus(status);
    String desc = "Statut : " + previous + " → " + status
        + (StringUtils.hasText(note) ? " (" + note + ")" : "");
    flight.getEvents().add(event(flight, "STATUS", desc));
    return toDetail(flights.save(flight));
  }

  @Override
  @Transactional
  public FlightEventResponse addEvent(UUID id, FlightEventRequest r) {
    Flight flight = require(id);
    FlightEvent e = event(flight, r.eventType(), r.description());
    flight.getEvents().add(e);
    flights.save(flight);
    return toEvent(e);
  }

  @Override
  @Transactional
  public void delete(UUID id) {
    flights.delete(require(id));
  }

  // --- Helpers --------------------------------------------------------------

  private static Specification<Flight> spec(String flightNumber, FlightStatus status,
      String airlineCode, Instant from, Instant to) {
    return (root, query, cb) -> {
      List<Predicate> p = new ArrayList<>();
      if (StringUtils.hasText(flightNumber)) {
        p.add(cb.like(cb.lower(root.get("flightNumber")),
            "%" + flightNumber.trim().toLowerCase() + "%"));
      }
      if (status != null) {
        p.add(cb.equal(root.get("status"), status));
      }
      if (StringUtils.hasText(airlineCode)) {
        p.add(cb.equal(root.get("airline").get("code"), airlineCode.trim()));
      }
      if (from != null) {
        p.add(cb.greaterThanOrEqualTo(root.get("scheduledDeparture"), from));
      }
      if (to != null) {
        p.add(cb.lessThanOrEqualTo(root.get("scheduledDeparture"), to));
      }
      return cb.and(p.toArray(Predicate[]::new));
    };
  }

  private Flight require(UUID id) {
    return flights.findById(id).orElseThrow(() -> new NotFoundException("Flight not found: " + id));
  }

  private void apply(Flight f, FlightRequest r) {
    if (r.scheduledDeparture() != null && r.scheduledArrival() != null
        && r.scheduledArrival().isBefore(r.scheduledDeparture())) {
      throw new BadRequestException(
          "L'heure d'arrivée prévue ne peut pas précéder l'heure de départ prévue.");
    }
    if (r.actualDeparture() != null && r.actualArrival() != null
        && r.actualArrival().isBefore(r.actualDeparture())) {
      throw new BadRequestException(
          "L'heure d'arrivée réelle ne peut pas précéder l'heure de départ réelle.");
    }
    f.setFlightNumber(r.flightNumber());
    f.setAirline(airline(r.airlineCode()));
    f.setAircraftType(aircraftType(r.aircraftTypeCode()));
    f.setOrigin(airport(r.originCode()));
    f.setDestination(airport(r.destinationCode()));
    f.setScheduledDeparture(r.scheduledDeparture());
    f.setScheduledArrival(r.scheduledArrival());
    f.setActualDeparture(r.actualDeparture());
    f.setActualArrival(r.actualArrival());
    f.setRunway(r.runway());
    f.setStatus(r.status());
    f.setRemarks(r.remarks());
  }

  private Airline airline(String code) {
    return airlines.findByCode(code)
        .orElseThrow(() -> new NotFoundException("Unknown airline: " + code));
  }

  private AircraftType aircraftType(String code) {
    return aircraftTypes.findByCode(code)
        .orElseThrow(() -> new NotFoundException("Unknown aircraft type: " + code));
  }

  private Airport airport(String code) {
    return airports.findByCode(code)
        .orElseThrow(() -> new NotFoundException("Unknown airport: " + code));
  }

  private static FlightEvent event(Flight flight, String type, String description) {
    FlightEvent e = new FlightEvent();
    e.setFlight(flight);
    e.setEventType(type);
    e.setDescription(description);
    e.setOccurredAt(Instant.now());
    var auth = SecurityContextHolder.getContext().getAuthentication();
    e.setRecordedBy(auth == null ? "system" : auth.getName());
    return e;
  }

  private static FlightResponse toResponse(Flight f) {
    return new FlightResponse(
        f.getId(), f.getFlightNumber(),
        f.getAirline().getCode(), f.getAirline().getName(),
        f.getAircraftType().getCode(),
        f.getOrigin().getCode(), f.getDestination().getCode(),
        f.getScheduledDeparture(), f.getScheduledArrival(),
        f.getActualDeparture(), f.getActualArrival(),
        f.getRunway(), f.getStatus());
  }

  private static FlightDetailResponse toDetail(Flight f) {
    return new FlightDetailResponse(
        toResponse(f), f.getRemarks(),
        f.getEvents().stream().map(FlightServiceImpl::toEvent).toList());
  }

  private static FlightEventResponse toEvent(FlightEvent e) {
    return new FlightEventResponse(
        e.getId(), e.getEventType(), e.getDescription(), e.getOccurredAt(), e.getRecordedBy());
  }

  private static String csv(Object value) {
    if (value == null) {
      return "";
    }
    String s = value.toString();
    if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
      return "\"" + s.replace("\"", "\"\"") + "\"";
    }
    return s;
  }
}
