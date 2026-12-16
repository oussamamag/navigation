package com.navigation.security.rbac;

import com.navigation.documents.repository.ValidationDelegationRepository;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Data-driven authorization helper referenced from {@code @PreAuthorize} on the document
 * validation endpoints (SPEC §3.8). Review/approve actions are permitted when the caller either
 * holds {@code DOCUMENTS:VALIDATE} <em>or</em> has an active delegation to them for the document;
 * the delegation half — which depends on rows, not just authorities — is evaluated here so RBAC
 * stays entirely server-side in the annotation:
 *
 * <pre>{@code @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')
 *     or @docValidationAuthz.canReview(#id, authentication)")}</pre>
 */
@Component("docValidationAuthz")
@RequiredArgsConstructor
public class DocValidationAuthorizer {

  private final ValidationDelegationRepository delegations;

  /** True when {@code auth} holds an active validation delegation covering the document. */
  public boolean canReview(UUID documentId, Authentication auth) {
    if (auth == null || documentId == null || !auth.isAuthenticated()) {
      return false;
    }
    return delegations.hasActiveDelegation(documentId, auth.getName(), LocalDate.now());
  }
}
