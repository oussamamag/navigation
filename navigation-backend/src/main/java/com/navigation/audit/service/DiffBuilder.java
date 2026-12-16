package com.navigation.audit.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Small inline helper for building a before/after field diff in a service update method (SPEC
 * §9.4). Deliberately explicit/field-by-field rather than reflection-based: callers list exactly
 * the fields that are safe and meaningful to audit, so a sensitive field (e.g. a password hash)
 * is never captured by accident.
 *
 * <pre>{@code
 * List<FieldChange> changes = new DiffBuilder()
 *     .diff("email", user.getEmail(), request.email())
 *     .diff("enabled", user.isEnabled(), request.enabled())
 *     .build();
 * }</pre>
 */
public final class DiffBuilder {

  private final List<FieldChange> changes = new ArrayList<>();

  /** Records a change if {@code before} and {@code after} differ (compared via {@code equals}). */
  public DiffBuilder diff(String field, Object before, Object after) {
    String b = stringify(before);
    String a = stringify(after);
    if (!Objects.equals(b, a)) {
      changes.add(new FieldChange(field, b, a));
    }
    return this;
  }

  public List<FieldChange> build() {
    return List.copyOf(changes);
  }

  private static String stringify(Object value) {
    return value == null ? null : value.toString();
  }
}
