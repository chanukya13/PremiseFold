package com.premisefold.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("gemini")
public record GeminiSettings(String enabled, String apiKey, String model,
                             String timeoutSeconds, String maxOutputTokens) {
    public void requireReady() {
        if (!Boolean.parseBoolean(enabled)) {
            throw new AnalysisFailure(AnalysisFailure.Kind.DISABLED);
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new AnalysisFailure(AnalysisFailure.Kind.MISSING_KEY);
        }
        if (model == null || !model.matches("gemini-[a-z0-9][a-z0-9.-]{1,70}")
                || !apiKey.matches("[!-~]{1,512}")) {
            throw new AnalysisFailure(AnalysisFailure.Kind.CONFIGURATION);
        }
        seconds();
        tokens();
    }

    int seconds() {
        return bound(timeoutSeconds, 1, 90);
    }

    int tokens() {
        return bound(maxOutputTokens, 1024, 8192);
    }

    private static int bound(String value, int min, int max) {
        try {
            int number = Integer.parseInt(value);
            if (number >= min && number <= max) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Misconfigured AI must not stop the scoring application from starting.
        }
        throw new AnalysisFailure(AnalysisFailure.Kind.CONFIGURATION);
    }

    @Override
    public String toString() {
        return "GeminiSettings[redacted]";
    }
}
