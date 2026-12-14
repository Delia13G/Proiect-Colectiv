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

@Entity
@Table(name = "messages")
public class Message extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    public Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    public User sender;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 24)
    public ChatMessageType type = ChatMessageType.TEXT;

    @Column(name = "body", columnDefinition = "TEXT")
    public String body;

    @Column(name = "reply_to_id")
    public Long replyToId;

    @Column(name = "audio_duration")
    public Integer audioDuration;

    @Column(name = "audio_waveform", length = 500)
    public String audioWaveform;

    @Column(name = "is_edited", nullable = false)
    public boolean isEdited = false;

    @Column(name = "edited_at")
    public Instant editedAt;

    @Column(name = "is_deleted", nullable = false)
    public boolean isDeleted = false;

    @Column(name = "deleted_at")
    public Instant deletedAt;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (type == null) {
            type = ChatMessageType.TEXT;
        }
    }
}