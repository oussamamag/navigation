package com.navigation.documents.web;

import com.navigation.documents.service.AisService;
import com.navigation.documents.web.AisDtos.DistributeRequest;
import com.navigation.documents.web.AisDtos.DistributionResponse;
import com.navigation.documents.web.AisDtos.InboxItem;
import com.navigation.documents.web.AisDtos.ReceiptStatusResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * AIS targeted distribution and read receipts (SPEC §3.5). Distribution and receipt-status are
 * restricted to roles holding {@code DOCUMENTS:VALIDATE} (AIS / SUPERVISEUR / QUALITE per §8);
 * every reader can consult their own inbox and mark documents read. All mutations are auto-audited.
 */
@Tag(name = "AIS")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AisController {

  private final AisService aisService;

  @Operation(summary = "Distribute a document to roles / services / users")
  @PostMapping("/documents/{id}/distributions")
  @PreAuthorize("hasPermission('DOCUMENTS','CREATE') or hasPermission('DOCUMENTS','VALIDATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public List<DistributionResponse> distribute(
      @PathVariable UUID id, @Valid @RequestBody DistributeRequest request, Authentication auth) {
    return aisService.distribute(id, request, auth.getName());
  }

  @Operation(summary = "List the distribution targets of a document")
  @GetMapping("/documents/{id}/distributions")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')")
  public List<DistributionResponse> distributions(@PathVariable UUID id) {
    return aisService.listDistributions(id);
  }

  @Operation(summary = "Read-receipt status: who has / hasn't read a distributed document")
  @GetMapping("/documents/{id}/receipts")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')")
  public ReceiptStatusResponse receipts(@PathVariable UUID id) {
    return aisService.receiptStatus(id);
  }

  @Operation(summary = "My AIS inbox: documents distributed to me")
  @GetMapping("/ais/inbox")
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public List<InboxItem> inbox(Authentication auth) {
    List<String> roleCodes = auth.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .filter(a -> a.startsWith("ROLE_"))
        .map(a -> a.substring("ROLE_".length()))
        .toList();
    // Users are not attached to services in the current identity model, so no service matching.
    return aisService.inbox(auth.getName(), roleCodes, List.of());
  }

  @Operation(summary = "Mark a distributed document as read (idempotent)")
  @PostMapping("/ais/inbox/{id}/read")
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public InboxItem markRead(@PathVariable UUID id, Authentication auth) {
    return aisService.markRead(id, auth.getName());
  }
}
