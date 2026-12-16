package com.navigation.agents.web;

import com.navigation.agents.service.AgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Agents and their certifications (SPEC §8.5). Guarded by the AGENTS:* permissions. */
@Tag(name = "Agents")
@RestController
@RequestMapping("/api/v1/agents")
@RequiredArgsConstructor
public class AgentController {

  private final AgentService agentService;

  @Operation(summary = "List agents with certification roll-up")
  @GetMapping
  @PreAuthorize("hasPermission('AGENTS','READ')")
  public List<AgentResponse> list() {
    return agentService.list();
  }

  @Operation(summary = "Get an agent with certifications")
  @GetMapping("/{id}")
  @PreAuthorize("hasPermission('AGENTS','READ')")
  public AgentDetailResponse get(@PathVariable UUID id) {
    return agentService.get(id);
  }

  @Operation(summary = "Create an agent")
  @PostMapping
  @PreAuthorize("hasPermission('AGENTS','CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public AgentDetailResponse create(@Valid @RequestBody AgentRequest request) {
    return agentService.create(request);
  }

  @Operation(summary = "Update an agent")
  @PutMapping("/{id}")
  @PreAuthorize("hasPermission('AGENTS','UPDATE')")
  public AgentDetailResponse update(@PathVariable UUID id, @Valid @RequestBody AgentRequest request) {
    return agentService.update(id, request);
  }

  @Operation(summary = "Delete an agent")
  @DeleteMapping("/{id}")
  @PreAuthorize("hasPermission('AGENTS','DELETE')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id) {
    agentService.delete(id);
  }

  @Operation(summary = "Add a certification to an agent")
  @PostMapping("/{id}/certifications")
  @PreAuthorize("hasPermission('AGENTS','UPDATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public CertificationResponse addCertification(
      @PathVariable UUID id, @Valid @RequestBody CertificationRequest request) {
    return agentService.addCertification(id, request);
  }

  @Operation(summary = "Record a medical fitness check (visite médicale) for an agent")
  @PostMapping("/{id}/medical-visits")
  @PreAuthorize("hasPermission('AGENTS','UPDATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public MedicalVisitResponse addMedicalVisit(
      @PathVariable UUID id, @Valid @RequestBody MedicalVisitRequest request) {
    return agentService.addMedicalVisit(id, request);
  }

  @Operation(summary = "List an agent's medical visits, most recent first — health data, reserved "
      + "to agent management (AGENTS:UPDATE), not to every reader of the agent list")
  @GetMapping("/{id}/medical-visits")
  @PreAuthorize("hasPermission('AGENTS','UPDATE')")
  public List<MedicalVisitResponse> medicalVisits(@PathVariable UUID id) {
    return agentService.listMedicalVisits(id);
  }

  @Operation(summary = "Record a training (formation) for an agent")
  @PostMapping("/{id}/trainings")
  @PreAuthorize("hasPermission('AGENTS','UPDATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public TrainingResponse addTraining(
      @PathVariable UUID id, @Valid @RequestBody TrainingRequest request) {
    return agentService.addTraining(id, request);
  }

  @Operation(summary = "List an agent's trainings, most recent first")
  @GetMapping("/{id}/trainings")
  @PreAuthorize("hasPermission('AGENTS','READ')")
  public List<TrainingResponse> trainings(@PathVariable UUID id) {
    return agentService.listTrainings(id);
  }
}
