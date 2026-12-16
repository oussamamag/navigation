package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Contrôle de fidélité des chiffres : tout nombre de la réponse doit venir des sources. */
class AnswerChecksTest {

  private static final String CONTEXT = """
      [Source : Procedure Tour - Basse visibilite (v4)]
      2.2 Phase active : lorsque la RVR descend sous 550 m, les procédures LVP sont déclarées.
      2.3 Levée : lorsque la RVR repasse au-dessus de 800 m pendant 15 minutes.
      Espacement augmenté entre arrivées successives : 6 NM minimum.
      [Source : SUP 045/26 - Travaux piste 09/27 (v2)]
      Chaque nuit de 22h00 à 05h30 UTC. TODA de la piste 14/32 limitée à 2 400 m.
      """;

  @Test
  void aFaithfulAnswerHasNothingToVerify() {
    String answer = "Les LVP sont levées quand la RVR repasse au-dessus de 800 m pendant 15 minutes.";
    assertThat(AnswerChecks.unsupportedNumbers(answer, CONTEXT)).isEmpty();
  }

  @Test
  void anInventedFigureIsFlagged() {
    String answer = "La phase active est déclarée sous 600 m de RVR, espacement 6 NM.";
    assertThat(AnswerChecks.unsupportedNumbers(answer, CONTEXT)).containsExactly("600");
  }

  @Test
  void equivalentWritingsAreRecognised() {
    // 2 400 / 2400, 22h00 / 22:00, 5h30 / 05h30, 14/32, 09 (de la piste 09/27).
    String answer = "Travaux de 22:00 à 5h30 ; TODA 2400 m sur la 14/32 ; ILS de la piste 09 indisponible.";
    assertThat(AnswerChecks.unsupportedNumbers(answer, CONTEXT)).isEmpty();
  }

  @Test
  void anInventedTimeIsFlagged() {
    assertThat(AnswerChecks.unsupportedNumbers("Les travaux commencent à 23h00.", CONTEXT))
        .containsExactly("23h00");
  }

  @Test
  void listNumberingIsNotTakenForAValue() {
    String answer = "1. Activer les zones ILS.\n2. Espacer les arrivées de 6 NM.";
    assertThat(AnswerChecks.unsupportedNumbers(answer, CONTEXT)).isEmpty();
  }

  @Test
  void anAnswerWithoutNumbersIsFine() {
    assertThat(AnswerChecks.unsupportedNumbers("Le chef de tour décide.", CONTEXT)).isEmpty();
    assertThat(AnswerChecks.unsupportedNumbers(null, CONTEXT)).isEmpty();
  }
}
