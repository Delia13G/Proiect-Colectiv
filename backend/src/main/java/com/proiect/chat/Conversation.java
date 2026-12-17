package com.proiect.chat;

import java.time.Instant;

import com.proiect.common.LensType;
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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "conversations")
public class Conversation extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "lens", nullable = false, length = 32)
    public LensType lens;

    @Column(name = "is_group", nullable = false)
    public boolean isGroup = false;

    @Column(name = "direct_key", length = 120)
    public String directKey;

    @Column(name = "name", length = 150)
    public String name;

    @Column(name = "description", length = 1000)
    public String description;

    @Column(name = "avatar_url", length = 500)
    public String avatarUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    public User createdBy;

    @Column(name = "last_message_id")
    public Long lastMessageId;

    @Column(name = "last_message_at")
    public Instant lastMessageAt;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public static String buildDirectKey(LensType lens, Long userAId, Long userBId) {
        long min = Math.min(userAId, userBId);
        long max = Math.max(userAId, userBId);
        return lens.name() + ":" + min + ":" + max;
    }
}