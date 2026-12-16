package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.ai.rag.RagDtos.ThreadExchange;
import com.navigation.common.exception.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Conversations persistantes : on ne rouvre que ses propres fils, avec leurs sources. */
class ConversationHistoryServiceTest {

  private final AiConversationRepository repo = mock(AiConversationRepository.class);
  private final ConversationHistoryService service = new ConversationHistoryService(repo);

  @Test
  void reopeningAThreadReturnsItsExchangesWithTheirSources() {
    UUID thread = UUID.randomUUID();
    AiConversation c = new AiConversation();
    c.setQuestion("Quand lève-t-on les LVP ?");
    c.setAnswer("Quand la RVR repasse au-dessus de 800 m pendant 15 minutes.");
    c.setKind("ASK");
    AiReference ref = new AiReference();
    ref.setConversation(c);
    ref.setDocumentId(UUID.randomUUID());
    ref.setDocumentTitle("Procedure Tour - Basse visibilite");
    ref.setVersionNumber(4);
    c.getReferences().add(ref);
    when(repo.findByThreadIdAndActorOrderByCreatedAtAsc(thread, "agent1")).thenReturn(List.of(c));

    List<ThreadExchange> exchanges = service.thread(thread, "agent1");

    assertThat(exchanges).hasSize(1);
    assertThat(exchanges.get(0).answer()).contains("800 m");
    assertThat(exchanges.get(0).sources()).extracting(s -> s.title())
        .containsExactly("Procedure Tour - Basse visibilite");
  }

  @Test
  void someoneElsesThreadLooksExactlyLikeAMissingOne() {
    UUID thread = UUID.randomUUID();
    // La requête est filtrée par auteur : pour un autre utilisateur, elle ne renvoie rien.
    when(repo.findByThreadIdAndActorOrderByCreatedAtAsc(thread, "intrus")).thenReturn(List.of());

    assertThatThrownBy(() -> service.thread(thread, "intrus")).isInstanceOf(NotFoundException.class);
  }
}
