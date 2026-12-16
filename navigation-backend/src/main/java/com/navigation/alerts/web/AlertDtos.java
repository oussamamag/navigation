package com.navigation.alerts.web;

import com.navigation.alerts.domain.AlertSeverity;
import com.navigation.alerts.domain.AlertStatus;
import com.navigation.alerts.domain.AlertType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AlertDtos {

  private AlertDtos() {}

  public record AlertResponse(
      UUID id,
      AlertType type,
      AlertSeverity severity,
      String title,
      String message,
      String sourceRef,
      AlertStatus status,
      String acknowledgedBy,
      Instant acknowledgedAt,
      Instant createdAt) {}

  public record AlertPage(List<AlertResponse> content, long total, int page, int size) {}
}
