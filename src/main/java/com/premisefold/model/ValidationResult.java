package com.premisefold.model;

import com.premisefold.enums.EvaluationFactor;
import com.premisefold.enums.ValidationCategory;

import java.util.List;

public record ValidationResult(
        StartupIdea idea,
        List<ScoreBreakdown> breakdown,
        double totalScore,
        ValidationCategory category,
        EvaluationFactor strongest,
        EvaluationFactor weakest) {

    public ValidationResult {
        breakdown = List.copyOf(breakdown);
    }
}
