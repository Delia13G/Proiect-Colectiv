package com.proiect.dating;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(name = "dating_swipes", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"user_id", "target_user_id"})
})
public class DatingSwipe extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "user_id", nullable = false)
    public Long userId;

    @Column(name = "target_user_id", nullable = false)
    public Long targetUserId;

    @Column(name = "direction", nullable = false, length = 32)
    public String direction; // 'PASS', 'LIKE', 'SUPER_LIKE'

    @Column(name = "created_at", nullable = false)
    public Instant createdAt = Instant.now();
}
