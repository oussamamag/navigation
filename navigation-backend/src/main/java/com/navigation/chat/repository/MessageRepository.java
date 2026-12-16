package com.navigation.chat.repository;

import com.navigation.chat.domain.Message;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageRepository extends JpaRepository<Message, UUID> {

  // :q passed as an empty string (never null) so it types as text — see DocumentRepository note.
  @Query("""
      select m from Message m
      where m.room.id = :roomId
        and (:q = '' or lower(m.content) like lower(concat('%', :q, '%')))
      order by m.createdAt asc
      """)
  List<Message> findByRoom(@Param("roomId") UUID roomId, @Param("q") String q);
}
