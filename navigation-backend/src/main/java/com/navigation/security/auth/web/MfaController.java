package com.navigation.security.auth.web;

import com.navigation.security.auth.MfaService;
import com.navigation.security.auth.dto.MfaDtos.MfaConfirmRequest;
import com.navigation.security.auth.dto.MfaDtos.MfaDisableRequest;
import com.navigation.security.auth.dto.MfaDtos.MfaSetupResponse;
import com.navigation.security.auth.dto.MfaDtos.MfaStatusResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Self-service TOTP/MFA enrollment (SPEC §9.1 "authentification forte"). Self-service, not
 * RBAC-matrix-gated — same {@code isAuthenticated()} convention as
 * {@code UserController#changeOwnPassword}: every endpoint here acts on the caller's own account
 * only (resolved from the {@link Principal}, never a path/body-supplied user id).
 */
@Tag(name = "MFA")
@RestController
@RequestMapping("/api/v1/users/me/mfa")
@RequiredArgsConstructor
public class MfaController {

  private final MfaService mfaService;

  @Operation(summary = "Whether MFA is currently enabled on my account")
  @GetMapping("/status")
  @PreAuthorize("isAuthenticated()")
  public MfaStatusResponse status(Principal principal) {
    return mfaService.status(principal.getName());
  }

  @Operation(summary = "Start MFA enrollment: generates a new secret + QR code. MFA is not "
      + "enabled yet — call /confirm with a valid code to activate it.")
  @PostMapping("/setup")
  @PreAuthorize("isAuthenticated()")
  public MfaSetupResponse setup(Principal principal) {
    return mfaService.setup(principal.getName());
  }

  @Operation(summary = "Activate MFA by confirming one valid code for the secret from /setup")
  @PostMapping("/confirm")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void confirm(Principal principal, @Valid @RequestBody MfaConfirmRequest request) {
    mfaService.confirm(principal.getName(), request.code());
  }

  @Operation(summary = "Disable MFA — requires the current password AND a valid TOTP code, "
      + "not a bare toggle")
  @PostMapping("/disable")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void disable(Principal principal, @Valid @RequestBody MfaDisableRequest request) {
    mfaService.disable(principal.getName(), request.currentPassword(), request.code());
  }
}
