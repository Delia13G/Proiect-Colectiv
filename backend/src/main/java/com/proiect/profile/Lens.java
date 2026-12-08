package com.proiect.profile;

import com.proiect.common.LensType;
import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "lenses",
    uniqueConstraints = @UniqueConstraint(name = "uq_lenses_profile_name", columnNames = {"profile_id", "name"})
)
public class Lens extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profile_id", nullable = false)
    public Profile profile;

    @Enumerated(EnumType.STRING)
    @Column(name = "lens_type", nullable = false, length = 32)
    public LensType lensType;

    @Column(name = "name", nullable = false, length = 100)
    public String name;

    @Column(name = "active", nullable = false)
    public boolean active = true;
}
