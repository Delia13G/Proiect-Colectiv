package com.proiect.profile;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.proiect.common.LensType;
import com.proiect.common.PresenceStatus;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Entity
@Table(name = "users")
public class User extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @NotBlank(message = "Username is required")
    @Column(unique = true, nullable = false, length = 100)
    public String username;

    @Column(name = "first_name", length = 100)
    public String firstName;

    @Column(name = "last_name", length = 100)
    public String lastName;

    @Email(message = "Invalid email format")
    @NotBlank(message = "Email is required")
    @Column(unique = true, nullable = false, length = 255)
    public String email;

    @Column(name = "email_verified", nullable = false)
    public boolean emailVerified = false;

    @Column(name = "student_email", unique = true, length = 255)
    public String studentEmail;

    @Column(name = "phone", length = 30)
    public String phone;

    @JsonIgnore
    @NotBlank(message = "Password hash is required")
    @Column(name = "password_hash", nullable = false, length = 255)
    public String passwordHash;

    @Column(name = "birth_date")
    public LocalDate birthDate;

    @Column(name = "avatar_url", length = 500)
    public String avatarUrl;

    @Column(name = "university", length = 150)
    public String university;

    @Column(name = "city", length = 150)
    public String city;

    @Column(name = "latitude")
    public Double latitude;

    @Column(name = "longitude")
    public Double longitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "presence_status", nullable = false, length = 32)
    public PresenceStatus presenceStatus = PresenceStatus.OFFLINE;

    @Enumerated(EnumType.STRING)
    @Column(name = "active_lens", nullable = false, length = 32)
    public LensType activeLens = LensType.SOCIAL;

    @Column(name = "last_active_at")
    public Instant lastActiveAt;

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
        if (presenceStatus == null) {
            presenceStatus = PresenceStatus.OFFLINE;
        }
        if (activeLens == null) {
            activeLens = LensType.SOCIAL;
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public boolean isVerifiedStudent() {
        return studentEmail != null && !studentEmail.trim().isEmpty();
    }

    public Integer computeAge() {
        if (birthDate == null) {
            return null;
        }
        return Period.between(birthDate, LocalDate.now()).getYears();
    }

    public String displayName() {
        String first = firstName != null ? firstName.trim() : "";
        String last = lastName != null ? lastName.trim() : "";
        String combined = (first + " " + last).trim();
        return combined.isEmpty() ? username : combined;
    }
}