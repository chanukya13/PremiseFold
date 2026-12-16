package com.premisefold.dto;

import java.util.List;

public record EvaluationCriteriaResponse(
        String methodologyVersion,
        int minRating,
        int maxRating,
        String formula,
        String classificationRule,
        List<Factor> factors,
        List<Band> classifications,
        String limitations) {

    public record Factor(String key, String label, int weight) {
    }

    public record Band(int minimumScore, String classification) {
    }
}
