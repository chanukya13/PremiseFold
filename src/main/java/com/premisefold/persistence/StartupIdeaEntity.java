package com.premisefold.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "startup_ideas")
public class StartupIdeaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    UUID id;

    @Column(name = "startup_name", nullable = false, length = 120)
    String name;
    @Column(name = "problem_statement", nullable = false, length = 2000)
    String problem;
    @Column(name = "proposed_solution", nullable = false, length = 2000)
    String solution;
    @Column(name = "target_customers", nullable = false, length = 500)
    String targetCustomers;
    @Column(name = "target_country", nullable = false, length = 100)
    String country;
    @Column(nullable = false, length = 100)
    String industry;
    @Column(name = "revenue_model", nullable = false, length = 500)
    String revenueModel;
    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    protected StartupIdeaEntity() {
    }
}
