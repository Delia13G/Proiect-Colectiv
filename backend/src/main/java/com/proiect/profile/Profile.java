package com.proiect.profile;

import com.proiect.common.LensType;
import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
    name = "profiles",
    uniqueConstraints = @UniqueConstraint(name = "uq_profiles_user_type", columnNames = {"user_id", "profile_type"})
)
public class Profile extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    public User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "profile_type", nullable = false, length = 32)
    public LensType profileType;

    @Column(name = "bio", length = 1000)
    public String bio;

    @Column(name = "role", length = 150)
    public String role;

    @Column(name = "organization", length = 200)
    public String organization;

    @Column(name = "occupation", length = 150)
    public String occupation;

    @Column(name = "vibe", length = 300)
    public String vibe;

    @Column(name = "domain", length = 100)
    public String domain;

    @Column(name = "avatar_override_url", length = 500)
    public String avatarOverrideUrl;

    @Column(name = "availability", length = 50)
    public String availability;

    @Column(name = "available_for_internship", nullable = false)
    public boolean availableForInternship = false;

    @Column(name = "looking_for", length = 50)
    public String lookingFor;

    @Column(name = "show_university", nullable = false)
    public boolean showUniversity = true;

    @Column(name = "is_paused", nullable = false)
    public boolean isPaused = false;

    @Column(name = "session_state", length = 255)
    public String sessionState;

    @Column(name = "prompt_question", length = 255)
    public String promptQuestion;

    @Column(name = "prompt_answer", length = 500)
    public String promptAnswer;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "profile_skills", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "skill", nullable = false, length = 100)
    public List<String> skills = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "profile_interests", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "interest", nullable = false, length = 100)
    public List<String> interests = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "profile_faculties", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "faculty", nullable = false, length = 100)
    public List<String> faculties = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "profile_links", joinColumns = @JoinColumn(name = "profile_id"))
    public List<ProfileLink> links = new ArrayList<>();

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