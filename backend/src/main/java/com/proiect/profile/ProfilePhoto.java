package com.proiect.profile;

import java.time.Instant;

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
import jakarta.persistence.Table;

@Entity
@Table(name = "profile_photos")
public class ProfilePhoto extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profile_id", nullable = false)
    public Profile profile;

    @Column(name = "media_asset_id", length = 36)
    public String mediaAssetId;

    @Column(name = "url", nullable = false, length = 500)
    public String url;

    @Column(name = "caption", length = 100)
    public String caption;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder = 0;

    @Column(name = "is_primary", nullable = false)
    public boolean isPrimary = false;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}