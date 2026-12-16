package com.navigation.integrations.tabular;

import com.navigation.common.exception.BadRequestException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Dispatches parsing to the {@link TabularReader} registered for a format. */
@Component
public class TabularReaders {

  private final Map<TabularFormat, TabularReader> readers = new EnumMap<>(TabularFormat.class);

  public TabularReaders(List<TabularReader> all) {
    for (TabularReader reader : all) {
      if (readers.putIfAbsent(reader.format(), reader) != null) {
        throw new IllegalStateException("Duplicate tabular reader for " + reader.format());
      }
    }
  }

  /** Upper bound on an uploaded payload, checked before any parsing (protects memory). */
  public static final int MAX_BYTES = 10 * 1024 * 1024;

  public TabularData read(TabularFormat format, byte[] content) {
    TabularReader reader = readers.get(format);
    if (reader == null) {
      throw new BadRequestException("Unsupported format: " + format);
    }
    if (content != null && content.length > MAX_BYTES) {
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
          "Payload exceeds " + MAX_BYTES + " bytes");
    }
    return reader.read(content);
  }
}
