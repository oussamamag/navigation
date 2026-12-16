package com.navigation.agents.web;

import com.navigation.agents.service.AgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Standalone operations on a single medical visit record (SPEC §8.5). */
@Tag(name = "Agents")
@RestController
@RequestMapping("/api/v1/medical-visits")
@RequiredArgsConstructor
public class MedicalVisitController {

  private final AgentService agentService;

  @Operation(summary = "Delete a medical visit record")
  @DeleteMapping("/{id}")
  @PreAuthorize("hasPermission('AGENTS','UPDATE')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id) {
    agentService.deleteMedicalVisit(id);
  }
}
