package com.navigation.chat.domain;

import com.navigation.common.domain.AuditableEntity;
import com.navigation.identity.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;

/** A conversation with an explicit membership (SPEC §8.7). */
@Entity
@Table(name = "chat_rooms")
@Getter
@Setter
public class ChatRoom extends AuditableEntity {

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false, length = 16)
  private RoomType type = RoomType.GROUP;

  @ManyToMany(fetch = FetchType.EAGER)
  @JoinTable(
      name = "chat_room_members",
      joinColumns = @JoinColumn(name = "room_id"),
      inverseJoinColumns = @JoinColumn(name = "user_id"))
  private Set<User> members = new HashSet<>();
}
