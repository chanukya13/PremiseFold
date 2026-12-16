package com.premisefold.enums;

public enum ValidationCategory {
    STRONG(80, "Strong candidate for further market validation"),
    PROMISING(60, "Promising but requires improvement"),
    RECONSIDER(0, "Reconsider key assumptions");

    private final int minimumScore;
    private final String label;

    ValidationCategory(int minimumScore, String label) {
        this.minimumScore = minimumScore;
        this.label = label;
    }

    public int minimumScore() {
        return minimumScore;
    }

    public String label() {
        return label;
    }

    public static ValidationCategory fromScore(double score) {
        if (!Double.isFinite(score) || score < 0 || score > 100) {
            throw new IllegalArgumentException("Score must be finite and between 0 and 100");
        }
        if (score >= STRONG.minimumScore) {
            return STRONG;
        }
        if (score >= PROMISING.minimumScore) {
            return PROMISING;
        }
        return RECONSIDER;
    }
}
