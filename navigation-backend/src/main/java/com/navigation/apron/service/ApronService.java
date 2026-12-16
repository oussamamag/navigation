package com.navigation.apron.service;

import com.navigation.apron.domain.ApronLog;
import com.navigation.apron.domain.ApronLogCategory;
import com.navigation.apron.domain.ApronSeverity;
import com.navigation.apron.repository.ApronLogRepository;
import com.navigation.apron.web.ApronDtos.ApronDailyReportData;
import com.navigation.apron.web.ApronDtos.ApronLogPage;
import com.navigation.apron.web.ApronDtos.ApronLogRequest;
import com.navigation.apron.web.ApronDtos.ApronLogResponse;
import com.navigation.common.exception.NotFoundException;
import com.navigation.common.export.TabularExport;
import com.navigation.flights.repository.FlightRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Apron/ramp coordination log and the daily movements report (SPEC §8.2). */
@Service
@RequiredArgsConstructor
public class ApronService {

  private final ApronLogRepository logs;
  private final FlightRepository flights;

  @Transactional(readOnly = true)
  public ApronLogPage list(LocalDate date, ApronLogCategory category, int page, int size) {
    var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    Page<ApronLog> result = logs.findAll(filter(date, category), pageable);
    return new ApronLogPage(
        result.getContent().stream().map(ApronService::toResponse).toList(),
        result.getTotalElements(), page, size);
  }

  @Transactional
  public ApronLogResponse create(ApronLogRequest request) {
    ApronLog entry = new ApronLog();
    entry.setCategory(request.category());
    entry.setSeverity(request.severity() == null ? ApronSeverity.INFO : request.severity());
    entry.setMessage(request.message());
    entry.setFlightNumber(request.flightNumber());
    return toResponse(logs.save(entry));
  }

  @Transactional
  public void delete(UUID id) {
    ApronLog entry = logs.findById(id)
        .orElseThrow(() -> new NotFoundException("Log entry not found: " + id));
    logs.delete(entry);
  }

  /** Daily report: movement count + the day's log entries, as CSV. */
  @Transactional(readOnly = true)
  public String dailyReportCsv(LocalDate date) {
    DailyData d = dailyData(date);
    StringBuilder sb = new StringBuilder("RAPPORT BUREAU DE PISTE - ").append(d.day()).append('\n');
    sb.append("mouvements_programmes,").append(d.movements()).append('\n');
    sb.append("entrees_journal,").append(d.entries().size()).append("\n\n");
    sb.append("heure,categorie,severite,agent,vol,message\n");
    for (ApronLog e : d.entries()) {
      sb.append(csv(e.getCreatedAt())).append(',')
          .append(e.getCategory()).append(',')
          .append(e.getSeverity()).append(',')
          .append(csv(e.getCreatedBy())).append(',')
          .append(csv(e.getFlightNumber())).append(',')
          .append(csv(e.getMessage())).append('\n');
    }
    return sb.toString();
  }

  /** Same report content as {@link #dailyReportCsv}, rendered as PDF. */
  @Transactional(readOnly = true)
  public byte[] dailyReportPdf(LocalDate date) {
    return TabularExport.toPdf("Rapport bureau de piste", sections(dailyData(date)));
  }

  /** Same report content as {@link #dailyReportCsv}, rendered as Excel. */
  @Transactional(readOnly = true)
  public byte[] dailyReportExcel(LocalDate date) {
    return TabularExport.toExcel("Rapport bureau de piste", sections(dailyData(date)));
  }

  /**
   * Same report content as {@link #dailyReportCsv}, as a DTO — used by {@code com.navigation.ai}
   * to ground an AI-drafted narrative in the real movements/log data (SPEC §8.8), never in the
   * model's own "knowledge" of what a shift report should say.
   */
  @Transactional(readOnly = true)
  public ApronDailyReportData dailyReportData(LocalDate date) {
    DailyData d = dailyData(date);
    return new ApronDailyReportData(
        d.day(), d.movements(), d.entries().stream().map(ApronService::toResponse).toList());
  }

  // --- helpers --------------------------------------------------------------

  private record DailyData(LocalDate day, long movements, List<ApronLog> entries) {}

  private DailyData dailyData(LocalDate date) {
    LocalDate day = date == null ? LocalDate.now(ZoneOffset.UTC) : date;
    Instant from = day.atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant to = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

    long movements = flights.count((root, q, cb) -> cb.and(
        cb.greaterThanOrEqualTo(root.get("scheduledDeparture"), from),
        cb.lessThan(root.get("scheduledDeparture"), to)));
    List<ApronLog> entries = logs.findAll(filter(day, null),
        Sort.by(Sort.Direction.ASC, "createdAt"));
    return new DailyData(day, movements, entries);
  }

  private static List<TabularExport.Section> sections(DailyData d) {
    List<List<String>> summary = List.of(
        List.of("mouvements_programmes", String.valueOf(d.movements())),
        List.of("entrees_journal", String.valueOf(d.entries().size())));
    List<List<String>> entries = new ArrayList<>();
    for (ApronLog e : d.entries()) {
      entries.add(List.of(
          str(e.getCreatedAt()), str(e.getCategory()), str(e.getSeverity()),
          str(e.getCreatedBy()), str(e.getFlightNumber()), str(e.getMessage())));
    }
    return List.of(
        new TabularExport.Section(d.day() + " — résumé", List.of("metric", "value"), summary),
        new TabularExport.Section("Journal",
            List.of("heure", "categorie", "severite", "agent", "vol", "message"), entries));
  }

  private static String str(Object value) {
    return value == null ? "" : value.toString();
  }

  private static Specification<ApronLog> filter(LocalDate date, ApronLogCategory category) {
    return (root, query, cb) -> {
      List<Predicate> p = new ArrayList<>();
      if (date != null) {
        Instant from = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        p.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
        p.add(cb.lessThan(root.get("createdAt"), to));
      }
      if (category != null) {
        p.add(cb.equal(root.get("category"), category));
      }
      return cb.and(p.toArray(Predicate[]::new));
    };
  }

  /** Package-visible so {@link ApronCoordinationService} reuses the same mapping. */
  static ApronLogResponse toResponse(ApronLog e) {
    return new ApronLogResponse(
        e.getId(), e.getCategory(), e.getSeverity(), e.getMessage(),
        e.getFlightNumber(), e.getCreatedBy(), e.getCreatedAt(),
        e.getCoordinationTarget(), e.getCoordinationStatus(), e.getCoordinationNote(),
        e.getCoordinationRoutedBy(), e.getCoordinationRoutedAt(),
        e.getCoordinationResolutionNote(), e.getCoordinationRespondedBy(),
        e.getCoordinationRespondedAt());
  }

  private static String csv(Object value) {
    if (value == null) {
      return "";
    }
    String s = value.toString();
    return (s.contains(",") || s.contains("\"") || s.contains("\n"))
        ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
  }
}
