package com.navigation.integrations.tabular;

import com.navigation.common.exception.BadRequestException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Format-agnostic view of a parsed sheet: normalized header names plus one map per data row.
 * Header normalization is trim + lower-case + spaces to underscores. Blank cells are {@code null}.
 * Every reader (CSV, XLSX, future formats) produces this shape, so row mapping is written once.
 */
public record TabularData(List<String> headers, List<Map<String, String>> rows) {

  /** Upper bound on data rows accepted in one payload (protects the import from abuse). */
  public static final int MAX_DATA_ROWS = 10_000;

  /**
   * Builds the table from raw text cells. {@code table.get(0)} is the header row; the caller must
   * have already rejected tables with fewer than two rows.
   */
  public static TabularData fromTable(List<List<String>> table) {
    if (table.size() - 1 > MAX_DATA_ROWS) {
      throw new BadRequestException(
          "Too many data rows (max " + MAX_DATA_ROWS + " per import)");
    }
    List<String> headers = new ArrayList<>();
    for (String h : table.get(0)) {
      headers.add(normalizeHeader(h));
    }
    List<Map<String, String>> rows = new ArrayList<>(table.size() - 1);
    for (int i = 1; i < table.size(); i++) {
      List<String> cells = table.get(i);
      Map<String, String> row = new HashMap<>();
      for (int c = 0; c < headers.size(); c++) {
        String v = c < cells.size() && cells.get(c) != null ? cells.get(c).trim() : null;
        row.put(headers.get(c), v == null || v.isEmpty() ? null : v);
      }
      rows.add(row);
    }
    return new TabularData(headers, rows);
  }

  public static String normalizeHeader(String raw) {
    return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
  }

  public boolean hasColumn(String name) {
    return headers.contains(name);
  }
}
