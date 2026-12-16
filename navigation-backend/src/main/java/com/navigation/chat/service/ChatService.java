package com.navigation.chat.service;

import com.navigation.chat.domain.ChatRoom;
import com.navigation.chat.domain.Message;
import com.navigation.chat.repository.ChatRoomRepository;
import com.navigation.chat.repository.MessageRepository;
import com.navigation.chat.web.ChatDtos.CreateRoomRequest;
import com.navigation.chat.web.ChatDtos.MessageResponse;
import com.navigation.chat.web.ChatDtos.RoomResponse;
import com.navigation.common.exception.NotFoundException;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chat use-cases. Messages are persisted then delivered to each room member's private queue via
 * {@link SimpMessagingTemplate}, so only members receive them (SPEC §8.7 — secure & traceable).
 */
@Service
@RequiredArgsConstructor
public class ChatService {

  private final ChatRoomRepository rooms;
  private final MessageRepository messages;
  private final UserRepository users;
  private final SimpMessagingTemplate messaging;

  @Transactional(readOnly = true)
  public List<RoomResponse> listRooms(String username) {
    return rooms.findRoomsForUser(username).stream().map(ChatService::toRoom).toList();
  }

  /** Usernames available to add to a room (any authenticated user may pick colleagues). */
  @Transactional(readOnly = true)
  public List<String> directory() {
    return users.findAll().stream().map(User::getUsername).sorted().toList();
  }

  @Transactional
  public RoomResponse createRoom(CreateRoomRequest request, String creator) {
    ChatRoom room = new ChatRoom();
    room.setName(request.name());
    room.setType(request.type());
    room.getMembers().add(requireUser(creator));
    if (request.memberUsernames() != null) {
      request.memberUsernames().forEach(u -> room.getMembers().add(requireUser(u)));
    }
    return toRoom(rooms.save(room));
  }

  @Transactional(readOnly = true)
  public List<MessageResponse> history(UUID roomId, String query, String username) {
    requireMembership(roomId, username);
    String q = query == null ? "" : query.trim();
    return messages.findByRoom(roomId, q).stream().map(ChatService::toMessage).toList();
  }

  @Transactional
  public MessageResponse send(UUID roomId, String content, String sender) {
    ChatRoom room = requireMembership(roomId, sender);
    Message message = new Message();
    message.setRoom(room);
    message.setSender(sender);
    message.setContent(content);
    MessageResponse dto = toMessage(messages.save(message));

    // Real-time fan-out to every member's private queue.
    room.getMembers().forEach(m ->
        messaging.convertAndSendToUser(m.getUsername(), "/queue/messages", dto));
    return dto;
  }

  @Transactional
  public MessageResponse togglePin(UUID messageId, String username) {
    Message message = messages.findById(messageId)
        .orElseThrow(() -> new NotFoundException("Message not found: " + messageId));
    requireMembership(message.getRoom().getId(), username);
    message.setPinned(!message.isPinned());
    return toMessage(messages.save(message));
  }

  // --- helpers --------------------------------------------------------------

  private User requireUser(String username) {
    return users.findByUsername(username)
        .orElseThrow(() -> new NotFoundException("Unknown user: " + username));
  }

  private ChatRoom requireMembership(UUID roomId, String username) {
    ChatRoom room = rooms.findById(roomId)
        .orElseThrow(() -> new NotFoundException("Room not found: " + roomId));
    boolean member = room.getMembers().stream().anyMatch(u -> u.getUsername().equals(username));
    if (!member) {
      throw new AccessDeniedException("Not a member of this room");
    }
    return room;
  }

  private static RoomResponse toRoom(ChatRoom r) {
    var members = r.getMembers().stream().map(User::getUsername).sorted().toList();
    return new RoomResponse(r.getId(), r.getName(), r.getType(), members, members.size());
  }

  private static MessageResponse toMessage(Message m) {
    return new MessageResponse(
        m.getId(), m.getRoom().getId(), m.getSender(), m.getContent(), m.isPinned(), m.getCreatedAt());
  }
}
