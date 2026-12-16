package com.navigation.integrations.tabular;

import com.navigation.common.exception.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * RFC-4180-style CSV reader: double-quoted fields with escaped quotes, CRLF or LF records, and an
 * optional UTF-8 BOM (Excel adds one). The body is decoded as UTF-8.
 */
@Component
public class CsvTabularReader implements TabularReader {

  private static final char BOM = '﻿';

  @Override
  public TabularFormat format() {
    return TabularFormat.CSV;
  }

  @Override
  public TabularData read(byte[] content) {
    return readText(content == null ? null : new String(content, StandardCharsets.UTF_8));
  }

  public TabularData readText(String csv) {
    if (csv == null || csv.isBlank()) {
      throw new BadRequestException("CSV body is empty");
    }
    String text = csv.charAt(0) == BOM ? csv.substring(1) : csv;
    List<List<String>> table = readRecords(text);
    if (table.size() < 2) {
      throw new BadRequestException("CSV must have a header row and at least one data row");
    }
    return TabularData.fromTable(table);
  }

  /** Split CSV into records/fields, honouring double-quoted fields with escaped quotes. */
  private static List<List<String>> readRecords(String csv) {
    List<List<String>> records = new ArrayList<>();
    List<String> current = new ArrayList<>();
    StringBuilder field = new StringBuilder();
    boolean inQuotes = false;
    for (int i = 0; i < csv.length(); i++) {
      char c = csv.charAt(i);
      if (inQuotes) {
        if (c == '"') {
          if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
            field.append('"');
            i++;
          } else {
            inQuotes = false;
          }
        } else {
          field.append(c);
        }
      } else if (c == '"') {
        inQuotes = true;
      } else if (c == ',') {
        current.add(field.toString());
        field.setLength(0);
      } else if (c == '\n' || c == '\r') {
        if (c == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') {
          i++;
        }
        current.add(field.toString());
        field.setLength(0);
        if (!(current.size() == 1 && current.get(0).isBlank())) {
          records.add(current);
        }
        current = new ArrayList<>();
      } else {
        field.append(c);
      }
    }
    if (field.length() > 0 || !current.isEmpty()) {
      current.add(field.toString());
      if (!(current.size() == 1 && current.get(0).isBlank())) {
        records.add(current);
      }
    }
    return records;
  }
}
