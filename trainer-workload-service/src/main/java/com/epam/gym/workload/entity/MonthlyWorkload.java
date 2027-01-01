package com.epam.gym.workload.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "monthly_workloads",
        uniqueConstraints = @UniqueConstraint(columnNames = {"trainer_id", "workload_year", "workload_month"}))
public class MonthlyWorkload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "trainer_id", nullable = false)
    private TrainerWorkload trainer;

    // "year" and "month" are reserved words in H2
    @Column(name = "workload_year", nullable = false)
    private int year;

    @Column(name = "workload_month", nullable = false)
    private int month;

    @Column(nullable = false)
    private long duration;

    protected MonthlyWorkload() {}

    public MonthlyWorkload(TrainerWorkload trainer, int year, int month) {
        this.trainer = trainer;
        this.year = year;
        this.month = month;
    }

    public void add(long minutes) {
        duration += minutes;
    }

    /** The total never goes below zero. */
    public void subtract(long minutes) {
        duration = Math.max(0, duration - minutes);
    }

    public int getYear() { return year; }
    public int getMonth() { return month; }
    public long getDuration() { return duration; }
}
