package com.premisefold.model;

import com.premisefold.enums.EvaluationFactor;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record ValidationInput(StartupIdea idea, Map<EvaluationFactor, Integer> ratings) {
    public ValidationInput {
        // Retain nulls so validation can identify the specific missing field or rating.
        if (ratings != null) {
            ratings = Collections.unmodifiableMap(new LinkedHashMap<>(ratings));
        }
    }
}
