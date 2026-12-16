package com.navigation.ai.rag;

import com.navigation.ai.rag.RagDtos.SourceRef;
import com.navigation.ai.rag.RagDtos.ThreadExchange;
import com.navigation.ai.rag.RagDtos.ThreadSummary;
import com.navigation.common.exception.NotFoundException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conversations persistantes de l'assistant : la liste « Mes conversations » et la réouverture
 * d'un fil. Lecture seule, et strictement limitée à l'auteur : le fil d'un autre utilisateur
 * répond « introuvable », exactement comme un fil qui n'existe pas (on ne révèle pas son existence).
 */
@Service
@RequiredArgsConstructor
public class ConversationHistoryService {

  static final int MAX_THREADS = 30;

  private final AiConversationRepository conversations;

  @Transactional(readOnly = true)
  public List<ThreadSummary> threadsOf(String actor) {
    return conversations.findThreadsOf(actor, MAX_THREADS).stream()
        .map(r -> new ThreadSummary(r.getThreadId(), title(r.getFirstQuestion()),
            r.getExchanges(), r.getLastAt()))
        .toList();
  }

  @Transactional(readOnly = true)
  public List<ThreadExchange> thread(UUID threadId, String actor) {
    List<AiConversation> rows = conversations.findByThreadIdAndActorOrderByCreatedAtAsc(threadId, actor);
    if (rows.isEmpty()) {
      throw new NotFoundException("Conversation introuvable");
    }
    return rows.stream()
        .map(c -> new ThreadExchange(c.getId(), c.getQuestion(), c.getAnswer(), "SYNTHESIS".equals(c.getKind()),
            c.getReferences().stream()
                .map(r -> new SourceRef(r.getDocumentId(), r.getDocumentTitle(), r.getVersionNumber()))
                .toList(),
            c.getCreatedAt()))
        .toList();
  }

  private static String title(String firstQuestion) {
    if (firstQuestion == null) {
      return "Conversation";
    }
    String q = firstQuestion.replaceFirst("^Synthèse : ", "").strip();
    return q.length() > 80 ? q.substring(0, 80) + "…" : q;
  }
}
