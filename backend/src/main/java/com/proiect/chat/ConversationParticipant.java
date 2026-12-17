package com.proiect.chat;

import java.time.Instant;

import com.proiect.profile.User;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "conversation_participants",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_conversation_participant",
        columnNames = {"conversation_id", "user_id"}
    )
)
public class ConversationParticipant extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    public Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    public User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 16)
    public ParticipantRole role = ParticipantRole.MEMBER;

    @Column(name = "is_pinned", nullable = false)
    public boolean isPinned = false;

    @Column(name = "is_muted", nullable = false)
    public boolean isMuted = false;

    @Column(name = "manual_unread", nullable = false)
    public boolean manualUnread = false;

    @Column(name = "last_read_message_id")
    public Long lastReadMessageId;

    @Column(name = "last_read_at")
    public Instant lastReadAt;

    @Column(name = "cleared_at")
    public Instant clearedAt;

    @Column(name = "joined_at", nullable = false)
    public Instant joinedAt;

    @PrePersist
    void onCreate() {
        if (joinedAt == null) {
            joinedAt = Instant.now();
        }
        if (role == null) {
            role = ParticipantRole.MEMBER;
        }
    }
}