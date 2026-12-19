package com.premisefold.ai;

import org.springframework.http.HttpStatus;

import java.util.Map;

public final class AnalysisFailure extends RuntimeException {
    public enum Kind {
        DISABLED(503, "AI generation is disabled."),
        MISSING_KEY(503, "The server has no Gemini API key configured."),
        CONFIGURATION(503, "Check the server's Gemini model and limits."),
        MODEL_UNAVAILABLE(503, "Gemini could not find this model or API route. Check model access and API version."),
        REGION_UNAVAILABLE(503, "Gemini is unavailable from this server location. Check regional eligibility."),
        PROJECT_PRECONDITION(503, "Gemini requires a project prerequisite. Check project eligibility in AI Studio."),
        SCHEMA_REJECTED(503, "Gemini rejected the report schema. Check the server's schema version."),
        REQUEST_REJECTED(503, "Gemini rejected the request. Check the model's supported generation settings."),
        CREDENTIALS(503, "Check Gemini credentials and project access."),
        PROVIDER_LIMIT(503, "Gemini quota or rate limit reached. Try later."),
        UNAVAILABLE(503, "Gemini is busy or unavailable. Wait a moment, then retry this saved evaluation."),
        NETWORK(503, "The server lost contact with Gemini. Check the server's internet connection."),
        TLS(503, "The server could not establish a secure connection to Gemini. Check its TLS configuration."),
        CLIENT_ERROR(502, "The server could not process Gemini's response. Check the Gemini client configuration."),
        TIMEOUT(504, "Gemini did not finish in time."),
        BLOCKED(502, "Gemini blocked this request or response."),
        TRUNCATED(502, "Gemini returned an incomplete report."),
        EMPTY(502, "Gemini returned no report."),
        INVALID(502, "Gemini returned an invalid analysis."),
        BUSY(409, "Analysis is already in progress. Retrieve its status."),
        SUPERSEDED(409, "This generation attempt is no longer current."),
        LIMITED(429, "Local generation limit reached. Wait one minute."),
        MISSING(404, "No analysis exists for this evaluation.");

        private final HttpStatus status;
        private final String message;

        Kind(int status, String message) {
            this.status = HttpStatus.valueOf(status);
            this.message = message;
        }
    }

    private final Kind kind;
    private final Map<String, String> fieldErrors;

    public AnalysisFailure(Kind kind) {
        this(kind, Map.of());
    }

    private AnalysisFailure(Kind kind, Map<String, String> fieldErrors) {
        super(kind.message);
        this.kind = kind;
        this.fieldErrors = fieldErrors;
    }

    static AnalysisFailure invalid(String field, String rule) {
        return new AnalysisFailure(Kind.INVALID, Map.of(field, rule));
    }

    public Map<String, String> fieldErrors() {
        return fieldErrors;
    }

    public Kind kind() {
        return kind;
    }

    public HttpStatus status() {
        return kind.status;
    }
}
