package com.premisefold.enums;

public enum EvaluationFactor {
    PROBLEM_SEVERITY("Problem severity", 20),
    MARKET_DEMAND("Market demand", 20),
    WILLINGNESS_TO_PAY("Willingness to pay", 15),
    COMPETITIVE_DIFFERENTIATION("Competitive differentiation", 15),
    TECHNICAL_FEASIBILITY("Technical feasibility", 10),
    BUSINESS_MODEL_VIABILITY("Business model viability", 10),
    CUSTOMER_ACCESSIBILITY("Customer accessibility", 5),
    EXECUTION_READINESS("Execution readiness", 5);

    private final String label;
    private final int weight;

    EvaluationFactor(String label, int weight) {
        this.label = label;
        this.weight = weight;
    }

    static {
        int total = 0;
        for (EvaluationFactor factor : values()) {
            if (factor.weight <= 0) {
                throw new IllegalStateException(factor + " must have a positive weight");
            }
            total += factor.weight;
        }
        if (total != 100) {
            throw new IllegalStateException("Factor weights must total 100, got " + total);
        }
    }

    public String label() {
        return label;
    }

    public int weight() {
        return weight;
    }
}
