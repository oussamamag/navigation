package com.navigation.integrations.service;

import com.navigation.common.exception.BadRequestException;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.integrations.tabular.TabularData;
import com.navigation.integrations.tabular.TabularFormat;
import com.navigation.integrations.tabular.TabularReaders;
import com.navigation.integrations.web.IntegrationDtos.FlightImportRow;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Maps a format-agnostic {@link TabularData} (CSV or XLSX) onto {@link FlightImportRow}s (Phase 3E).
 * Columns are resolved by normalized header name (order-independent, aliases tolerated), matching
 * the export column set. Structurally malformed input (empty body, missing header or data rows,
 * missing {@code flight_number} column) is a 400; per-cell issues are left as nulls so the
 * downstream row validation reports them individually rather than failing the batch.
 */
@Component
@RequiredArgsConstructor
public class FlightImportParser {

  private final TabularReaders readers;

  public List<FlightImportRow> parse(TabularFormat format, byte[] content) {
    return toRows(readers.read(format, content));
  }

  public List<FlightImportRow> toRows(TabularData data) {
    if (!data.hasColumn("flight_number")) {
      throw new BadRequestException("Header must include a flight_number column");
    }
    List<FlightImportRow> rows = new ArrayList<>(data.rows().size());
    for (Map<String, String> r : data.rows()) {
      rows.add(new FlightImportRow(
          r.get("flight_number"),
          firstOf(r, "airline_code", "airline"),
          firstOf(r, "aircraft_type_code", "aircraft_type"),
          firstOf(r, "origin_code", "origin"),
          firstOf(r, "destination_code", "destination"),
          instant(r.get("scheduled_departure")),
          instant(r.get("scheduled_arrival")),
          instant(r.get("actual_departure")),
          instant(r.get("actual_arrival")),
          r.get("runway"),
          status(r.get("status")),
          r.get("remarks")));
    }
    return rows;
  }

  private static String firstOf(Map<String, String> row, String... names) {
    for (String name : names) {
      String v = row.get(name);
      if (v != null) {
        return v;
      }
    }
    return null;
  }

  private static Instant instant(String v) {
    if (v == null) {
      return null;
    }
    try {
      return Instant.parse(v);
    } catch (RuntimeException e) {
      return null; // reported downstream as a missing required field
    }
  }

  private static FlightStatus status(String v) {
    if (v == null) {
      return null;
    }
    try {
      return FlightStatus.valueOf(v.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
