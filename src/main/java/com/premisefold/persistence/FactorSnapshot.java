package com.premisefold.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

@Embeddable
public class FactorSnapshot {
    @Column(name = "evaluation_factor", nullable = false, length = 80)
    String key;
    @Column(name = "factor_label", nullable = false, length = 120)
    String label;
    @Column(name = "factor_position", nullable = false)
    int position;
    @Column(nullable = false)
    int rating;
    @Column(nullable = false)
    int weight;
    @Column(name = "weighted_contribution", nullable = false, precision = 4, scale = 1)
    BigDecimal contribution;

    protected FactorSnapshot() {
    }
}
