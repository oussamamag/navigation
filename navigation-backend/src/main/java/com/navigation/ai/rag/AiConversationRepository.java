package com.navigation.ai.rag;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiConversationRepository extends JpaRepository<AiConversation, UUID> {

  /**
   * The latest exchanges of one conversation thread, newest first — restricted to the author, so a
   * user can never continue (or read through the assistant) someone else's conversation.
   */
  List<AiConversation> findTop3ByThreadIdAndActorOrderByCreatedAtDesc(UUID threadId, String actor);

  /** Every exchange of one of the author's threads, oldest first (to reopen a conversation). */
  List<AiConversation> findByThreadIdAndActorOrderByCreatedAtAsc(UUID threadId, String actor);

  /** One line per conversation thread of the author: its first question, size and last activity. */
  interface ThreadRow {
    UUID getThreadId();

    String getFirstQuestion();

    long getExchanges();

    Instant getLastAt();
  }

  @Query(value = """
      select c.thread_id as threadId,
             (array_agg(c.question order by c.created_at))[1] as firstQuestion,
             count(*) as exchanges,
             max(c.created_at) as lastAt
      from ai_conversations c
      where c.actor = :actor and c.thread_id is not null
      group by c.thread_id
      order by max(c.created_at) desc
      limit :limit
      """, nativeQuery = true)
  List<ThreadRow> findThreadsOf(@Param("actor") String actor, @Param("limit") int limit);
}
