package com.navigation.ai.rag;

import java.util.Map;
import reactor.core.publisher.Flux;

/**
 * Réponse progressive commune aux fonctions IA : relaie chaque morceau de texte du modèle sous
 * forme d'événement {@code token} et renvoie le texte complet, qui est ensuite enregistré comme
 * pour une réponse classique.
 */
final class AiStreams {

  private AiStreams() {}

  static String pipe(Flux<String> tokens, RagService.StreamSink sink) {
    StringBuilder full = new StringBuilder();
    for (String token : tokens.toIterable()) {
      if (token == null || token.isEmpty()) {
        continue;
      }
      full.append(token);
      sink.send(Map.of("type", "token", "text", token));
    }
    return full.toString();
  }
}
