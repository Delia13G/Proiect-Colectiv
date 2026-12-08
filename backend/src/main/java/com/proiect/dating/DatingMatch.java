package com.proiect.dating;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "dating_matches")
public class DatingMatch extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "user_one_id", nullable = false)
    public Long userOneId;

    @Column(name = "user_two_id", nullable = false)
    public Long userTwoId;

    @Column(name = "chat_room_id")
    public Long chatRoomId;

    @Column(name = "matched_at", nullable = false)
    public Instant matchedAt = Instant.now();
}
