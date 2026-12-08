package com.proiect.pro;

import com.proiect.profile.Profile;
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
import java.time.Instant;

@Entity
@Table(
    name = "pro_connections",
    uniqueConstraints = @UniqueConstraint(name = "uq_pro_connections_pair", columnNames = {"requester_id", "target_user_id"})
)
public class ProConnection extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    public User requester;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_user_id", nullable = false)
    public User targetUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_profile_id", nullable = false)
    public Profile targetProfile;

    @Column(name = "pitch_message", nullable = false, length = 1000)
    public String pitchMessage;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    public ProConnectionStatus status = ProConnectionStatus.PENDING;

    @Column(name = "conversation_id")
    public Long conversationId;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "responded_at")
    public Instant respondedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (status == null) {
            status = ProConnectionStatus.PENDING;
        }
    }
}
