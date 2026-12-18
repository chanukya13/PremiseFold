package com.premisefold.model;

import com.premisefold.enums.EvaluationFactor;

import java.util.Map;

/** Fictional founder input shared by the console and the public worked example. */
public final class MediQueue {
    private MediQueue() {}

    public static ValidationInput example() {
        StartupIdea idea = new StartupIdea(
                "MediQueue",
                "Patients experience long waiting times at clinics.",
                "A digital appointment booking and queue management platform.",
                "Small and medium-sized clinics",
                "India",
                "Healthcare software",
                "Monthly subscription paid by clinics.");
        Map<EvaluationFactor, Integer> ratings = Map.of(
                EvaluationFactor.PROBLEM_SEVERITY, 9,
                EvaluationFactor.MARKET_DEMAND, 8,
                EvaluationFactor.WILLINGNESS_TO_PAY, 7,
                EvaluationFactor.COMPETITIVE_DIFFERENTIATION, 6,
                EvaluationFactor.TECHNICAL_FEASIBILITY, 8,
                EvaluationFactor.BUSINESS_MODEL_VIABILITY, 7,
                EvaluationFactor.CUSTOMER_ACCESSIBILITY, 6,
                EvaluationFactor.EXECUTION_READINESS, 7);
        return new ValidationInput(idea, ratings);
    }
}
