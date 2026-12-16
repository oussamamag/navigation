package com.navigation.chat.web;

import com.navigation.chat.service.ChatService;
import com.navigation.chat.web.ChatDtos.CreateRoomRequest;
import com.navigation.chat.web.ChatDtos.MessageResponse;
import com.navigation.chat.web.ChatDtos.RoomResponse;
import com.navigation.chat.web.ChatDtos.SendMessageRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chat REST API (SPEC §8.7). Any authenticated user may chat; membership is enforced per room.
 * Sending a message persists it and pushes it to members over WebSocket.
 */
@Tag(name = "Chat")
@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatController {

  private final ChatService chatService;

  @Operation(summary = "List rooms the current user belongs to")
  @GetMapping("/rooms")
  @PreAuthorize("isAuthenticated()")
  public List<RoomResponse> rooms(Principal principal) {
    return chatService.listRooms(principal.getName());
  }

  @Operation(summary = "List usernames available to add to a room")
  @GetMapping("/users")
  @PreAuthorize("isAuthenticated()")
  public List<String> directory() {
    return chatService.directory();
  }

  @Operation(summary = "Create a room")
  @PostMapping("/rooms")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.CREATED)
  public RoomResponse createRoom(@Valid @RequestBody CreateRoomRequest request, Principal principal) {
    return chatService.createRoom(request, principal.getName());
  }

  @Operation(summary = "Message history for a room (optionally filtered by text)")
  @GetMapping("/rooms/{id}/messages")
  @PreAuthorize("isAuthenticated()")
  public List<MessageResponse> history(
      @PathVariable UUID id, @RequestParam(required = false) String q, Principal principal) {
    return chatService.history(id, q, principal.getName());
  }

  @Operation(summary = "Send a message to a room")
  @PostMapping("/rooms/{id}/messages")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.CREATED)
  public MessageResponse send(
      @PathVariable UUID id, @Valid @RequestBody SendMessageRequest request, Principal principal) {
    return chatService.send(id, request.content(), principal.getName());
  }

  @Operation(summary = "Pin / unpin a message")
  @PutMapping("/messages/{id}/pin")
  @PreAuthorize("isAuthenticated()")
  public MessageResponse togglePin(@PathVariable UUID id, Principal principal) {
    return chatService.togglePin(id, principal.getName());
  }
}
