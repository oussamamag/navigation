package com.navigation.chat.repository;

import com.navigation.chat.domain.ChatRoom;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, UUID> {

  @Query("select distinct r from ChatRoom r join r.members m where m.username = :username order by r.name")
  List<ChatRoom> findRoomsForUser(@Param("username") String username);
}
