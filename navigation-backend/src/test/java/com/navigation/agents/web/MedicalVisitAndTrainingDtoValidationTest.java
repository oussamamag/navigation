package com.navigation.agents.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.navigation.agents.domain.MedicalVisitResult;
import com.navigation.agents.domain.TrainingOutcome;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Bean-validation constraints backing the {@code @Valid} gate on {@link MedicalVisitRequest} and
 * {@link TrainingRequest} — a missing visit date/result or training title/completion date is
 * rejected as a 400 before any record is persisted.
 */
class MedicalVisitAndTrainingDtoValidationTest {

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
  void medicalVisitMissingDateAndResultIsRejected() {
    var violations = validator.validate(new MedicalVisitRequest(null, "Dr X", null, null, null));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("visitDate"));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("result"));
  }

  @Test
  void medicalVisitWithRequiredFieldsPasses() {
    var violations = validator.validate(
        new MedicalVisitRequest(LocalDate.now(), "Dr X", MedicalVisitResult.APTE, null, null));
    assertThat(violations).isEmpty();
  }

  @Test
  void trainingMissingTitleAndCompletionDateIsRejected() {
    var violations = validator.validate(
        new TrainingRequest("  ", null, null, null, TrainingOutcome.EN_COURS, null));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("title"));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("completionDate"));
  }

  @Test
  void trainingWithNonPositiveDurationIsRejected() {
    var violations = validator.validate(
        new TrainingRequest("Formation X", "ENNA", LocalDate.now(), 0, TrainingOutcome.REUSSI, null));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("durationHours"));
  }

  @Test
  void trainingWithRequiredFieldsPasses() {
    var violations = validator.validate(
        new TrainingRequest("Formation X", "ENNA", LocalDate.now(), 8, TrainingOutcome.REUSSI, null));
    assertThat(violations).isEmpty();
  }
}
