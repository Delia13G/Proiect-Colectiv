package com.proiect.dating;

import com.proiect.profile.User;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Default dating preferences record initialized atomically during user registration.
 * Owned by Dev 3 ({@code com.proiect.dating}).
 */
@Entity
@Table(name = "dating_preferences")
public class DatingPreference extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    public User user;

    @Column(name = "min_age", nullable = false)
    public int minAge = 18;

    @Column(name = "max_age", nullable = false)
    public int maxAge = 30;

    @Column(name = "max_distance_km", nullable = false)
    public int maxDistanceKm = 50;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "dating_preference_interests", joinColumns = @JoinColumn(name = "dating_preference_id"))
    @Column(name = "interest", nullable = false, length = 100)
    public List<String> interests = new ArrayList<>();

    @Column(name = "verified_students_only", nullable = false)
    public boolean verifiedStudentsOnly = false;

    @Column(name = "same_university_only", nullable = false)
    public boolean sameUniversityOnly = false;

    @Column(name = "is_paused", nullable = false)
    public boolean isPaused = false;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
