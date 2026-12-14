package com.proiect.dailyquestion;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "daily_question_options")
public class DailyQuestionOption extends PanacheEntityBase {

    @Id
    @Column(name = "id", length = 64)
    public String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    public DailyQuestion question;

    @Column(name = "label", nullable = false, length = 255)
    public String label;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder = 0;
}