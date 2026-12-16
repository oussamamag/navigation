package com.navigation.security.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.navigation.common.exception.BadRequestException;
import com.navigation.common.exception.ConflictException;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.UserRepository;
import com.navigation.security.auth.dto.MfaDtos.MfaSetupResponse;
import com.navigation.security.crypto.TotpSecretCipher;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Covers TOTP enrollment/activation/deactivation (SPEC §9.1). Uses the real
 * {@link TotpSecretCipher} and the real {@code dev.samstevens.totp} code generator so a "valid
 * code" in these tests is a genuine current TOTP value, not a stub.
 */
@ExtendWith(MockitoExtension.class)
class MfaServiceTest {

  @Mock private UserRepository users;
  @Mock private PasswordEncoder passwordEncoder;

  private final TotpSecretCipher cipher = new TotpSecretCipher("unit-test-totp-key-32bytes-min-ok!!");
  private MfaService mfaService;

  @BeforeEach
  void setUp() {
    mfaService = new MfaService(users, cipher, passwordEncoder);
    ReflectionTestUtils.setField(mfaService, "issuer", "Navigation-Test");
  }

  private static User user() {
    User user = new User();
    user.setUsername("alice");
    user.setEmail("alice@navigation.local");
    user.setPasswordHash("bcrypt-hash");
    return user;
  }

  /** Computes a genuine current code for a raw (unencrypted) base32 secret, like an authenticator app. */
  private static String currentCodeFor(String rawSecret) throws Exception {
    return new DefaultCodeGenerator(HashingAlgorithm.SHA1)
        .generate(rawSecret, System.currentTimeMillis() / 1000 / 30);
  }

  @Test
  void setupGeneratesSecretAndQrCodeWithoutEnablingMfaYet() {
    User user = user();
    when(users.findByUsername("alice")).thenReturn(Optional.of(user));

    MfaSetupResponse response = mfaService.setup("alice");

    assertThat(response.secret()).isNotBlank();
    assertThat(response.qrCodeDataUri()).startsWith("data:image/png;base64,");
    assertThat(user.isMfaEnabled()).isFalse();
    assertThat(user.getMfaSecretEncrypted()).isNotBlank().isNotEqualTo(response.secret());
  }

  @Test
  void setupRefusesToRegenerateWhileAlreadyEnabled() {
    User user = user();
    user.setMfaEnabled(true);
    when(users.findByUsername("alice")).thenReturn(Optional.of(user));

    assertThatThrownBy(() -> mfaService.setup("alice")).isInstanceOf(ConflictException.class);
  }

  @Test
  void confirmActivatesMfaWithAValidCode() throws Exception {
    User user = user();
    when(users.findByUsername("alice")).thenReturn(Optional.of(user));
    MfaSetupResponse setup = mfaService.setup("alice");

    mfaService.confirm("alice", currentCodeFor(setup.secret()));

    assertThat(user.isMfaEnabled()).isTrue();
  }

  @Test
  void confirmRejectsAnInvalidCode() {
    User user = user();
    when(users.findByUsername("alice")).thenReturn(Optional.of(user));
    mfaService.setup("alice");

    assertThatThrownBy(() -> mfaService.confirm("alice", "000000"))
        .isInstanceOf(BadRequestException.class);
    assertThat(user.isMfaEnabled()).isFalse();
  }

  @Test
  void disableRequiresBothCurrentPasswordAndAValidCode() throws Exception {
    User user = user();
    when(users.findByUsername("alice")).thenReturn(Optional.of(user));
    MfaSetupResponse setup = mfaService.setup("alice");
    mfaService.confirm("alice", currentCodeFor(setup.secret()));
    String code = currentCodeFor(setup.secret());

    when(passwordEncoder.matches("wrong", user.getPasswordHash())).thenReturn(false);
    assertThatThrownBy(() -> mfaService.disable("alice", "wrong", code))
        .isInstanceOf(BadRequestException.class);
    assertThat(user.isMfaEnabled()).isTrue(); // still enabled: password check failed

    when(passwordEncoder.matches("correct", user.getPasswordHash())).thenReturn(true);
    mfaService.disable("alice", "correct", code);
    assertThat(user.isMfaEnabled()).isFalse();
    assertThat(user.getMfaSecretEncrypted()).isNull();
  }

  @Test
  void verifyCodeReturnsFalseWhenNoSecretIsEnrolledYet() {
    assertThat(mfaService.verifyCode(user(), "123456")).isFalse();
  }
}
