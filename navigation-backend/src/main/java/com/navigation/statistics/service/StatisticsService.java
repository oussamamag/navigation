package com.navigation.statistics.service;

import com.navigation.common.export.TabularExport;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.FlightRepository;
import com.navigation.statistics.web.StatisticsDtos.CategoryCount;
import com.navigation.statistics.web.StatisticsDtos.Overview;
import jakarta.persistence.criteria.Predicate;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Traffic statistics (SPEC §8.4). Aggregates flights in-memory over the selected window — fine for
 * MVP volumes; move to SQL GROUP BY if the dataset grows large.
 */
@Service
@RequiredArgsConstructor
public class StatisticsService {

  private final FlightRepository flights;

  @Transactional(readOnly = true)
  public Overview overview(Instant from, Instant to) {
    List<Flight> data = flights.findAll(range(from, to));
    long total = data.size();
    long delayed = data.stream().filter(f -> f.getStatus() == FlightStatus.DELAYED).count();
    long cancelled = data.stream().filter(f -> f.getStatus() == FlightStatus.CANCELLED).count();

    return new Overview(
        total, delayed, cancelled,
        pct(delayed, total), avgDelayMinutes(data), pct(cancelled, total),
        data.stream().map(f -> f.getAirline().getCode()).distinct().count(),
        byStatus(data),
        counts(data, f -> f.getAircraftType().getCode(), 12),
        counts(data, f -> f.getAirline().getCode(), 12),
        byHour(data),
        monthly(data),
        counts(data, f -> f.getOrigin().getCode(), 12),
        counts(data, f -> f.getDestination().getCode(), 12));
  }

  public String exportCsv(Instant from, Instant to) {
    Overview o = overview(from, to);
    StringBuilder sb = new StringBuilder("metric,value\n");
    sb.append("total_flights,").append(o.totalFlights()).append('\n');
    sb.append("delayed,").append(o.delayed()).append('\n');
    sb.append("cancelled,").append(o.cancelled()).append('\n');
    sb.append("delay_rate_pct,").append(o.delayRatePct()).append('\n');
    sb.append("avg_delay_minutes,").append(o.avgDelayMinutes()).append('\n');
    sb.append("cancellation_rate_pct,").append(o.cancellationRatePct()).append('\n');
    appendSection(sb, "by_aircraft_type", o.byAircraftType());
    appendSection(sb, "by_airline", o.byAirline());
    appendSection(sb, "by_status", o.byStatus());
    appendSection(sb, "by_origin", o.byOrigin());
    appendSection(sb, "by_destination", o.byDestination());
    return sb.toString();
  }

  /** Same metrics as {@link #exportCsv}, rendered as PDF. */
  public byte[] exportPdf(Instant from, Instant to) {
    return TabularExport.toPdf("Statistiques de trafic", sections(overview(from, to)));
  }

  /** Same metrics as {@link #exportCsv}, rendered as Excel. */
  public byte[] exportExcel(Instant from, Instant to) {
    return TabularExport.toExcel("Statistiques de trafic", sections(overview(from, to)));
  }

  private static List<TabularExport.Section> sections(Overview o) {
    List<List<String>> summary = List.of(
        List.of("total_flights", String.valueOf(o.totalFlights())),
        List.of("delayed", String.valueOf(o.delayed())),
        List.of("cancelled", String.valueOf(o.cancelled())),
        List.of("delay_rate_pct", String.valueOf(o.delayRatePct())),
        List.of("avg_delay_minutes", String.valueOf(o.avgDelayMinutes())),
        List.of("cancellation_rate_pct", String.valueOf(o.cancellationRatePct())));

    return List.of(
        new TabularExport.Section("Indicateurs", List.of("metric", "value"), summary),
        categorySection("Par type d'appareil", o.byAircraftType()),
        categorySection("Par compagnie", o.byAirline()),
        categorySection("Par statut", o.byStatus()),
        categorySection("Par provenance", o.byOrigin()),
        categorySection("Par destination", o.byDestination()));
  }

  private static TabularExport.Section categorySection(String heading, List<CategoryCount> rows) {
    List<List<String>> data = rows.stream()
        .map(c -> List.of(c.label(), String.valueOf(c.count())))
        .toList();
    return new TabularExport.Section(heading, List.of("label", "count"), data);
  }

  // --- aggregations ---------------------------------------------------------

  private static Specification<Flight> range(Instant from, Instant to) {
    return (root, query, cb) -> {
      List<Predicate> p = new ArrayList<>();
      if (from != null) {
        p.add(cb.greaterThanOrEqualTo(root.get("scheduledDeparture"), from));
      }
      if (to != null) {
        p.add(cb.lessThanOrEqualTo(root.get("scheduledDeparture"), to));
      }
      return cb.and(p.toArray(Predicate[]::new));
    };
  }

  private static List<CategoryCount> counts(
      List<Flight> data, java.util.function.Function<Flight, String> key, int limit) {
    return data.stream()
        .collect(Collectors.groupingBy(key, Collectors.counting()))
        .entrySet().stream()
        .map(e -> new CategoryCount(e.getKey(), e.getValue()))
        .sorted(Comparator.comparingLong(CategoryCount::count).reversed())
        .limit(limit)
        .toList();
  }

  private static List<CategoryCount> byStatus(List<Flight> data) {
    Map<FlightStatus, Long> m = data.stream()
        .collect(Collectors.groupingBy(Flight::getStatus, Collectors.counting()));
    List<CategoryCount> out = new ArrayList<>();
    for (FlightStatus s : FlightStatus.values()) {
      long c = m.getOrDefault(s, 0L);
      if (c > 0) {
        out.add(new CategoryCount(s.name(), c));
      }
    }
    return out;
  }

  private static List<CategoryCount> byHour(List<Flight> data) {
    long[] hours = new long[24];
    for (Flight f : data) {
      if (f.getScheduledDeparture() != null) {
        hours[f.getScheduledDeparture().atZone(ZoneOffset.UTC).getHour()]++;
      }
    }
    List<CategoryCount> out = new ArrayList<>(24);
    for (int h = 0; h < 24; h++) {
      out.add(new CategoryCount(String.format("%02d", h), hours[h]));
    }
    return out;
  }

  private static List<CategoryCount> monthly(List<Flight> data) {
    Map<YearMonth, Long> m = new TreeMap<>();
    for (Flight f : data) {
      if (f.getScheduledDeparture() != null) {
        YearMonth ym = YearMonth.from(f.getScheduledDeparture().atZone(ZoneOffset.UTC));
        m.merge(ym, 1L, Long::sum);
      }
    }
    Map<YearMonth, Long> last12 = m.entrySet().stream()
        .skip(Math.max(0, m.size() - 12))
        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
            (a, b) -> a, LinkedHashMap::new));
    return last12.entrySet().stream()
        .map(e -> new CategoryCount(e.getKey().toString(), e.getValue()))
        .toList();
  }

  private static double pct(long part, long total) {
    return total == 0 ? 0.0 : Math.round(part * 1000.0 / total) / 10.0;
  }

  /**
   * Mean minutes late over flights with both times recorded and an actual departure strictly
   * after the scheduled one — there's no "delay cause" field in the model, so duration is the
   * one honestly achievable metric here (SPEC §8.4 "analyse des retards").
   */
  private static double avgDelayMinutes(List<Flight> data) {
    List<Long> delays = data.stream()
        .filter(f -> f.getScheduledDeparture() != null && f.getActualDeparture() != null)
        .map(f -> Duration.between(f.getScheduledDeparture(), f.getActualDeparture()).toMinutes())
        .filter(m -> m > 0)
        .toList();
    if (delays.isEmpty()) {
      return 0.0;
    }
    double avg = delays.stream().mapToLong(Long::longValue).average().orElse(0.0);
    return Math.round(avg * 10.0) / 10.0;
  }

  private static void appendSection(StringBuilder sb, String name, List<CategoryCount> rows) {
    for (CategoryCount c : rows) {
      sb.append(name).append(':').append(c.label()).append(',').append(c.count()).append('\n');
    }
  }
}
