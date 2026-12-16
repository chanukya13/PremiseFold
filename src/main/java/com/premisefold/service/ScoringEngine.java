package com.premisefold.service;

import com.premisefold.enums.EvaluationFactor;
import com.premisefold.enums.ValidationCategory;
import com.premisefold.model.ScoreBreakdown;
import com.premisefold.model.ValidationInput;
import com.premisefold.model.ValidationResult;
import com.premisefold.validation.InputValidator;

import java.util.ArrayList;
import java.util.List;

public final class ScoringEngine {
    public ValidationResult evaluate(ValidationInput input) {
        InputValidator.validate(input);

        List<ScoreBreakdown> rows = new ArrayList<>();
        int totalTenths = 0;
        ScoreBreakdown strongest = null;
        ScoreBreakdown weakest = null;

        for (EvaluationFactor factor : EvaluationFactor.values()) {
            int rating = input.ratings().get(factor);
            // rating / 10.0 * weight, accumulated in exact tenths of a point.
            int tenths = rating * factor.weight();
            totalTenths += tenths;
            ScoreBreakdown row = new ScoreBreakdown(factor, rating, tenths / 10.0);
            rows.add(row);

            // Compare raw ratings. Strict comparisons keep the first factor on a tie.
            if (strongest == null || rating > strongest.rating()) {
                strongest = row;
            }
            if (weakest == null || rating < weakest.rating()) {
                weakest = row;
            }
        }

        double score = totalTenths / 10.0;
        ValidationCategory category = ValidationCategory.fromScore(score);
        return new ValidationResult(input.idea(), rows, score, category, strongest.factor(), weakest.factor());
    }
}
