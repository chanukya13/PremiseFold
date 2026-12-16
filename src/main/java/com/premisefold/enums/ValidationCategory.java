package com.premisefold.enums;

public enum ValidationCategory {
    STRONG("Strong candidate for further market validation"),
    PROMISING("Promising but requires improvement"),
    RECONSIDER("Reconsider key assumptions");

    private final String label;

    ValidationCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static ValidationCategory fromScore(double score) {
        if (!Double.isFinite(score) || score < 0 || score > 100) {
            throw new IllegalArgumentException("Score must be finite and between 0 and 100");
        }
        if (score >= 80) {
            return STRONG;
        }
        if (score >= 60) {
            return PROMISING;
        }
        return RECONSIDER;
    }
}
