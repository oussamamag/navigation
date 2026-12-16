package com.navigation.chat.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A chat message. Append-only, timestamped (createdAt) and traceable (SPEC §8.7). */
@Entity
@Table(name = "messages")
@Getter
@Setter
public class Message extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "room_id", nullable = false)
  private ChatRoom room;

  @Column(name = "sender", nullable = false, length = 64)
  private String sender;

  @Column(name = "content", nullable = false, length = 4000)
  private String content;

  @Column(name = "pinned", nullable = false)
  private boolean pinned = false;
}
