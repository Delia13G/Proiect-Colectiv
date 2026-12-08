package com.proiect.social;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "social_squad_members")
@IdClass(SocialSquadMember.PK.class)
public class SocialSquadMember extends PanacheEntityBase {

    @Id
    @Column(name = "squad_id")
    public Long squadId;

    @Id
    @Column(name = "user_id")
    public Long userId;

    @Column(name = "joined_at", nullable = false)
    public Instant joinedAt;

    @PrePersist
    void prePersist() {
        if (joinedAt == null) {
            joinedAt = Instant.now();
        }
    }

    public static class PK implements Serializable {
        public Long squadId;
        public Long userId;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            PK pk = (PK) o;
            return Objects.equals(squadId, pk.squadId) && Objects.equals(userId, pk.userId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(squadId, userId);
        }
    }
}
