package com.premisefold.persistence;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "validation_results")
public class ValidationResultEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    UUID id;

    @OneToOne(fetch = FetchType.LAZY, cascade = {CascadeType.PERSIST, CascadeType.REMOVE}, optional = false)
    @JoinColumn(name = "startup_idea_id", nullable = false, unique = true)
    StartupIdeaEntity idea;

    @Column(name = "total_score", nullable = false, precision = 4, scale = 1)
    BigDecimal score;
    @Column(nullable = false, length = 120)
    String classification;
    @Column(name = "strongest_factor", nullable = false, length = 80)
    String strongestFactor;
    @Column(name = "weakest_factor", nullable = false, length = 80)
    String weakestFactor;
    @Column(name = "ratings_source", nullable = false, length = 40)
    String ratingsSource;
    @Column(name = "methodology_version", nullable = false, length = 32)
    String methodologyVersion;
    @Column(nullable = false, length = 500)
    String limitations;
    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @ElementCollection
    @CollectionTable(name = "evaluation_breakdowns", joinColumns = @JoinColumn(name = "validation_result_id"))
    @OrderBy("position ASC")
    List<FactorSnapshot> breakdown = new ArrayList<>();

    protected ValidationResultEntity() {
    }
}
