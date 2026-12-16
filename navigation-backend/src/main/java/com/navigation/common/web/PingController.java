package com.navigation.common.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** System endpoints used to prove the vertical slice (public + secured). */
@Tag(name = "System")
@RestController
@RequestMapping("/api/v1")
public class PingController {

  @Operation(summary = "Public liveness ping")
  @GetMapping("/ping")
  public Map<String, Object> ping() {
    return Map.of("status", "ok", "service", "navigation-backend", "time", Instant.now().toString());
  }

  @Operation(summary = "Secured ping (requires authentication)")
  @GetMapping("/secure/ping")
  @PreAuthorize("isAuthenticated()")
  public Map<String, Object> securePing() {
    return Map.of("status", "ok", "secured", true, "time", Instant.now().toString());
  }
}
