package com.navigation.integrations.tabular;

import com.navigation.common.exception.BadRequestException;
import java.util.Locale;

/**
 * Tabular file formats supported by the integrations module. The API name is the enum name
 * ({@code CSV}, {@code XLSX}); matching on request parameters is case-insensitive.
 */
public enum TabularFormat {

  CSV("text/csv", "csv"),
  XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx");

  private final String mediaType;
  private final String extension;

  TabularFormat(String mediaType, String extension) {
    this.mediaType = mediaType;
    this.extension = extension;
  }

  public String mediaType() {
    return mediaType;
  }

  public String extension() {
    return extension;
  }

  /** Resolves a {@code Content-Type} header (parameters such as charset are ignored). */
  public static TabularFormat fromMediaType(String contentType) {
    if (contentType == null || contentType.isBlank()) {
      throw new BadRequestException("Content-Type is required (text/csv or .xlsx)");
    }
    String base = contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
    for (TabularFormat f : values()) {
      if (f.mediaType.equals(base)) {
        return f;
      }
    }
    throw new BadRequestException("Unsupported content type: " + base);
  }

  /** Resolves a request parameter such as {@code format=csv}. */
  public static TabularFormat fromParam(String value) {
    if (value == null || value.isBlank()) {
      throw new BadRequestException("format is required (csv or xlsx)");
    }
    try {
      return valueOf(value.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new BadRequestException("Unsupported format: " + value);
    }
  }
}
