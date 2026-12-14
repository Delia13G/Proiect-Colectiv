package com.proiect.dailyquestion;

import com.proiect.common.LensType;
import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "daily_questions")
public class DailyQuestion extends PanacheEntityBase {

    @Id
    @Column(name = "id", length = 64)
    public String id;

    @Enumerated(EnumType.STRING)
    @Column(name = "lens", nullable = false, length = 32)
    public LensType lens;

    @Column(name = "question_type", nullable = false, length = 32)
    public String questionType; // "multiple_choice" | "open_text"

    @Column(name = "prompt", nullable = false, length = 500)
    public String prompt;

    @Column(name = "subtitle", length = 500)
    public String subtitle;

    @Column(name = "placeholder", length = 300)
    public String placeholder;

    @Column(name = "min_length", nullable = false)
    public int minLength = 3;

    @Column(name = "max_length", nullable = false)
    public int maxLength = 240;

    @Column(name = "active", nullable = false)
    public boolean active = true;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}