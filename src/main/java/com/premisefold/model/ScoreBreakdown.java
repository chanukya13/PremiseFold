package com.premisefold.model;

import com.premisefold.enums.EvaluationFactor;

public record ScoreBreakdown(EvaluationFactor factor, int rating, double contribution) {
    public int weight() {
        return factor.weight();
    }
}
