package com.proiect.social;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "social_squads")
public class SocialSquad extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, length = 150)
    public String name;

    @Column(length = 500)
    public String description;

    @Column(length = 100)
    public String category;

    @Column(name = "image_url", length = 500)
    public String imageUrl;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "social_squad_tags", joinColumns = @JoinColumn(name = "squad_id"))
    @Column(name = "tag", nullable = false, length = 100)
    public List<String> tags = new ArrayList<>();

    @Column(name = "creator_id", nullable = false)
    public Long creatorId;

    @Column(name = "chat_room_id")
    public Long chatRoomId;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = Instant.now();
        updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }
}