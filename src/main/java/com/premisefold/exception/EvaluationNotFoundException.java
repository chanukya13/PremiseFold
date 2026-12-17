package com.premisefold.exception;

public final class EvaluationNotFoundException extends RuntimeException {
    public EvaluationNotFoundException() {
        super("Saved evaluation not found.");
    }
}
