package com.navigation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Gouvernance de l'IA (SPEC §8.8) : aucune route n'interroge le modèle « directement », sans
 * documents, sans sources et sans journal. L'ancienne route de test /api/v1/ai/chat a été retirée.
 */
class AiGovernanceTest {

  @Test
  void thereIsNoUngovernedDirectChatRoute() {
    boolean hasChatRoute = Arrays.stream(AiController.class.getDeclaredMethods())
        .map(m -> m.getAnnotation(PostMapping.class))
        .filter(Objects::nonNull)
        .flatMap(a -> Stream.concat(Arrays.stream(a.value()), Arrays.stream(a.path())))
        .anyMatch("/chat"::equals);
    assertThat(hasChatRoute).isFalse();
  }

  @Test
  void aiServiceOnlyDescribesTheModelAndCannotCallIt() {
    boolean holdsAChatClient = Arrays.stream(AiService.class.getDeclaredFields())
        .anyMatch(f -> ChatClient.class.isAssignableFrom(f.getType()));
    assertThat(holdsAChatClient).isFalse();
  }
}
