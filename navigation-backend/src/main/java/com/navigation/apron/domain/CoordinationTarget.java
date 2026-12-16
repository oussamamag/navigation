package com.navigation.apron.domain;

/**
 * A service an apron log entry can be routed to for inter-service coordination (cahier des
 * charges §8.2 "coordination interservices"). Deliberately a closed set of the existing RBAC role
 * codes (SPEC §2) — never invent a new service here. {@code PISTE} itself is excluded (an apron
 * log is always authored by the piste office, so it cannot route to itself); {@code ADMIN} and
 * {@code CONSULTATION} are excluded because they are not operational "services" that coordinate
 * with the apron, not recipients of a coordination hand-off.
 */
public enum CoordinationTarget {
  ATC,
  AIS,
  RH_FORMATION,
  QUALITE,
  SUPERVISEUR
}
