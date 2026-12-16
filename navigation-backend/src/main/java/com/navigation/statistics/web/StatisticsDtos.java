package com.navigation.statistics.web;

import java.util.List;

public final class StatisticsDtos {

  private StatisticsDtos() {}

  /** A labelled magnitude used by every breakdown (status, aircraft, airline, hour, month). */
  public record CategoryCount(String label, long count) {}

  public record Overview(
      long totalFlights,
      long delayed,
      long cancelled,
      double delayRatePct,
      /** SPEC §8.4 "analyse des retards" — mean minutes late over flights with a positive delay. */
      double avgDelayMinutes,
      double cancellationRatePct,
      long distinctAirlines,
      List<CategoryCount> byStatus,
      List<CategoryCount> byAircraftType,
      List<CategoryCount> byAirline,
      List<CategoryCount> byHour,
      List<CategoryCount> monthly,
      /** SPEC §8.4 "répartition départ / arrivée": movements grouped by origin and by destination. */
      List<CategoryCount> byOrigin,
      List<CategoryCount> byDestination) {}
}
