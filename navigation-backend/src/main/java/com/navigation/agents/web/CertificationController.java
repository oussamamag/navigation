package com.navigation.agents.web;

import com.navigation.agents.service.AgentService;
import com.navigation.documents.service.DownloadPayload;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Certification-level operations and the expiring-certifications overview (RH). */
@Tag(name = "Certifications")
@RestController
@RequestMapping("/api/v1/certifications")
@RequiredArgsConstructor
public class CertificationController {

  private final AgentService agentService;

  @Operation(summary = "Certifications expiring within N days (or already expired)")
  @GetMapping("/expiring")
  @PreAuthorize("hasPermission('AGENTS','READ')")
  public List<ExpiringCertificationResponse> expiring(
      @RequestParam(name = "days", defaultValue = "30") int days) {
    return agentService.expiring(days);
  }

  @Operation(summary = "Update a certification")
  @PutMapping("/{id}")
  @PreAuthorize("hasPermission('AGENTS','UPDATE')")
  public CertificationResponse update(
      @PathVariable UUID id, @Valid @RequestBody CertificationRequest request) {
    return agentService.updateCertification(id, request);
  }

  @Operation(summary = "Delete a certification")
  @DeleteMapping("/{id}")
  @PreAuthorize("hasPermission('AGENTS','UPDATE')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id) {
    agentService.deleteCertification(id);
  }

  @Operation(summary = "Renewal history of a certification (SPEC §8.5), most recent first")
  @GetMapping("/{id}/renewals")
  @PreAuthorize("hasPermission('AGENTS','READ')")
  public List<CertificationRenewalResponse> renewals(@PathVariable UUID id) {
    return agentService.renewals(id);
  }

  @Operation(summary = "Attach (or replace) a certification's supporting document (justificatif)")
  @PostMapping(value = "/{id}/attachment", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasPermission('AGENTS','UPDATE')")
  public CertificationResponse uploadAttachment(
      @PathVariable UUID id, @RequestPart("file") MultipartFile file) {
    return agentService.uploadAttachment(id, file);
  }

  @Operation(summary = "Download a certification's supporting document (justificatif)")
  @GetMapping("/{id}/attachment")
  @PreAuthorize("hasPermission('AGENTS','READ')")
  public ResponseEntity<Resource> downloadAttachment(@PathVariable UUID id) {
    DownloadPayload p = agentService.downloadAttachment(id);
    MediaType type = p.contentType() == null
        ? MediaType.APPLICATION_OCTET_STREAM
        : MediaType.parseMediaType(p.contentType());
    return ResponseEntity.ok()
        .contentType(type)
        .contentLength(p.size())
        // Nom fourni à l'envoi : encodé (guillemets, accents) au lieu d'être recopié tel quel.
        .header(HttpHeaders.CONTENT_DISPOSITION, org.springframework.http.ContentDisposition
            .attachment().filename(p.fileName(), java.nio.charset.StandardCharsets.UTF_8)
            .build().toString())
        .body(p.resource());
  }
}
