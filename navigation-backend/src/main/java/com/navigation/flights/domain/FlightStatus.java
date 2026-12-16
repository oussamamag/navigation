package com.navigation.flights.domain;

/** Operational status of a flight/movement (SPEC §8.1). */
public enum FlightStatus {
  SCHEDULED,
  BOARDING,
  DEPARTED,
  EN_ROUTE,
  LANDED,
  DELAYED,
  CANCELLED,
  DIVERTED
}
