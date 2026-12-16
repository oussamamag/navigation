package com.navigation.chat.web;

import com.navigation.chat.domain.RoomType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Request/response DTOs for the chat module. */
public final class ChatDtos {

  private ChatDtos() {}

  public record RoomResponse(
      UUID id, String name, RoomType type, List<String> members, int memberCount) {}

  public record CreateRoomRequest(
      @NotBlank @Size(max = 120) String name,
      @NotNull RoomType type,
      List<String> memberUsernames) {}

  public record MessageResponse(
      UUID id, UUID roomId, String sender, String content, boolean pinned, Instant sentAt) {}

  public record SendMessageRequest(@NotBlank @Size(max = 4000) String content) {}
}
