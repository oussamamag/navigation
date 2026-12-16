package com.navigation.audit.web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AuditDtos {

  private AuditDtos() {}

  public record AuditLogResponse(
      UUID id,
      Instant timestamp,
      String actor,
      String action,
      String httpMethod,
      String path,
      Integer statusCode,
      String ip,
      /** Before/after field diff (SPEC §9.4); empty for actions with no tracked diff. */
      List<AuditChangeResponse> changes) {}

  /** One changed field, e.g. {@code ("email", "old@x.io", "new@x.io")}. */
  public record AuditChangeResponse(String field, String oldValue, String newValue) {}

  public record AuditPage(List<AuditLogResponse> content, long total, int page, int size) {}
}
