package com.premisefold.validation;

import com.premisefold.enums.EvaluationFactor;
import com.premisefold.exception.InvalidInputException;
import com.premisefold.model.StartupIdea;
import com.premisefold.model.ValidationInput;

import java.util.Map;

public final class InputValidator {
    public static final int MIN_RATING = 0;
    public static final int MAX_RATING = 10;

    private InputValidator() {
    }

    public static void validate(ValidationInput input) {
        if (input == null) {
            throw new InvalidInputException("input", "Validation input is required");
        }
        StartupIdea idea = input.idea();
        if (idea == null) {
            throw new InvalidInputException("idea", "Startup idea is required");
        }
        requireText("name", idea.getName());
        requireText("problem", idea.getProblem());
        requireText("solution", idea.getSolution());
        requireText("targetCustomers", idea.getTargetCustomers());
        requireText("country", idea.getCountry());
        requireText("industry", idea.getIndustry());
        requireText("revenueModel", idea.getRevenueModel());
        validateRatings(input.ratings());
    }

    private static void requireText(String field, String value) {
        if (value == null || value.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c))) {
            throw new InvalidInputException(field, "Startup " + field + " is required");
        }
    }

    // Check runtime types before unboxing, even if a caller passed a raw map.
    private static void validateRatings(Map<?, ?> ratings) {
        if (ratings == null) {
            throw new InvalidInputException("ratings", "Evaluation ratings are required");
        }
        for (Object key : ratings.keySet()) {
            if (!(key instanceof EvaluationFactor)) {
                throw new InvalidInputException("ratings", "Unsupported evaluation factor: " + key);
            }
        }
        for (EvaluationFactor factor : EvaluationFactor.values()) {
            if (!ratings.containsKey(factor)) {
                throw new InvalidInputException("ratings", "Missing rating for " + factor);
            }
            Object value = ratings.get(factor);
            if (!(value instanceof Integer rating) || rating < MIN_RATING || rating > MAX_RATING) {
                throw new InvalidInputException("ratings", "Rating for " + factor
                        + " must be an integer from " + MIN_RATING + " to " + MAX_RATING);
            }
        }
    }
}
