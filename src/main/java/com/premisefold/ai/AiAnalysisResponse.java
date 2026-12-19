package com.premisefold.ai;

import java.time.Instant;
import java.util.UUID;

public record AiAnalysisResponse(
        UUID evaluationId, UUID attemptId, Status status, String provider, String modelName,
        String promptVersion, String schemaVersion, Instant createdAt, Instant finishedAt,
        Long processingDurationMs, Integer inputTokens, Integer outputTokens, Integer thinkingTokens,
        String errorCode, AiReport report) {

    public enum Status { PROCESSING, COMPLETED, FAILED }
}
