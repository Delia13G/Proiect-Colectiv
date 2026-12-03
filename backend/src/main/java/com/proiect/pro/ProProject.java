package com.proiect.pro;

import com.proiect.profile.User;
import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "pro_projects")
public class ProProject extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    public User owner;

    @Column(name = "title", nullable = false, length = 200)
    public String title;

    @Column(name = "category", nullable = false, length = 100)
    public String category;

    @Column(name = "description", length = 2000)
    public String description;

    @Column(name = "icon", length = 32)
    public String icon;

    @Column(name = "progress", nullable = false)
    public int progress = 0;

    @Column(name = "due_date")
    public LocalDate dueDate;

    @Column(name = "due_soon_override", nullable = false)
    public boolean dueSoonOverride = false;

    @Column(name = "conversation_id")
    public Long conversationId;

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
}
