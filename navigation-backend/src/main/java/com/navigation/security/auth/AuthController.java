package com.navigation.security.auth;

import com.navigation.security.auth.dto.LoginRequest;
import com.navigation.security.auth.dto.LoginResponse;
import com.navigation.security.auth.dto.MfaVerifyRequest;
import com.navigation.security.auth.dto.TokenResponse;
import com.navigation.security.auth.dto.UserSummary;
import com.navigation.security.ldap.LdapAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Authentication")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

  private final AuthService authService;
  private final LdapAuthService ldapAuthService;

  @Operation(summary = "Authenticate with username/password. Returns a JWT directly, or an MFA "
      + "challenge (SPEC §9.1) if the account has TOTP MFA enabled — see POST /auth/mfa/verify.")
  @PostMapping("/login")
  public LoginResponse login(@Valid @RequestBody LoginRequest request) {
    return authService.login(request);
  }

  @Operation(summary = "Step 2 of an MFA login: exchange the challenge token + a 6-digit TOTP "
      + "code for a real JWT")
  @PostMapping("/mfa/verify")
  public TokenResponse verifyMfa(@Valid @RequestBody MfaVerifyRequest request) {
    return authService.verifyMfa(request);
  }

  @Operation(summary = "Authenticate against LDAP/AD (feature-flagged) and receive a JWT. "
      + "JIT-provisions the local account and maps directory groups to Navigation roles. "
      + "Returns 503 when LDAP is disabled.")
  @PostMapping("/ldap/login")
  public TokenResponse ldapLogin(@Valid @RequestBody LoginRequest request) {
    return ldapAuthService.login(request);
  }

  @Operation(summary = "Return the currently authenticated user")
  @GetMapping("/me")
  @PreAuthorize("isAuthenticated()")
  public UserSummary me(Authentication authentication) {
    return authService.me(authentication.getName());
  }
}
