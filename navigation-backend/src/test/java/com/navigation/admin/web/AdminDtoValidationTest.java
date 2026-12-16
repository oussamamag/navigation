package com.navigation.admin.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.navigation.admin.web.AdminDtos.CreateCategoryRequest;
import com.navigation.admin.web.AdminDtos.CreateCertificationTypeRequest;
import com.navigation.admin.web.AdminDtos.UpdateAlertSettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateAnomalySettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateCategoryRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Bean-validation constraints backing the {@code @Valid} gate on the Administration controllers
 * (SPEC §3.11/§9.3): a blank/malformed category code, a blank name, or an out-of-range threshold
 * must be rejected as 400 before any write happens.
 */
class AdminDtoValidationTest {

  private static ValidatorFactory factory;
  private static Validator validator;

  @BeforeAll
  static void init() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void close() {
    factory.close();
  }

  @Test
  void blankCategoryCodeIsRejected() {
    var violations = validator.validate(new CreateCategoryRequest("", "Nom"));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("code"));
  }

  @Test
  void lowercaseCategoryCodeIsRejected() {
    var violations = validator.validate(new CreateCategoryRequest("lowercase", "Nom"));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("code"));
  }

  @Test
  void wellFormedCategoryCodePasses() {
    assertThat(validator.validate(new CreateCategoryRequest("CIRCULAR_2", "Nom"))).isEmpty();
  }

  @Test
  void blankCategoryNameOnUpdateIsRejected() {
    var violations = validator.validate(new UpdateCategoryRequest("  "));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("name"));
  }

  @Test
  void certificationTypeValidityMonthsOutOfRangeIsRejected() {
    var violations =
        validator.validate(new CreateCertificationTypeRequest("SNOW", "Nom", 0));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("validityMonths"));
  }

  @Test
  void certificationTypeValidityMonthsWithinRangePasses() {
    assertThat(validator.validate(new CreateCertificationTypeRequest("SNOW", "Nom", 12))).isEmpty();
  }

  @Test
  void alertWarningDaysBelowOneIsRejected() {
    var violations = validator.validate(new UpdateAlertSettingsRequest(0, 30, 30, 1095));
    assertThat(violations)
        .anyMatch(v -> v.getPropertyPath().toString().equals("certificationsExpiryWarningDays"));
  }

  @Test
  void alertWarningDaysWithinRangePasses() {
    assertThat(validator.validate(new UpdateAlertSettingsRequest(30, 30, 30, 1095))).isEmpty();
  }

  @Test
  void documentRetentionDaysBelowFloorIsRejected() {
    var violations = validator.validate(new UpdateAlertSettingsRequest(30, 30, 30, 10));
    assertThat(violations)
        .anyMatch(v -> v.getPropertyPath().toString().equals("documentRetentionDays"));
  }

  @Test
  void outlierSigmaBelowFloorIsRejected() {
    var violations = validator.validate(new UpdateAnomalySettingsRequest(30, 0.0, 60));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("outlierSigma"));
  }

  @Test
  void anomalySettingsWithinRangePasses() {
    assertThat(validator.validate(new UpdateAnomalySettingsRequest(30, 3.0, 60))).isEmpty();
  }
}
