package com.premisefold.ai;

import com.premisefold.ai.AiAnalysisResponse.Status;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_analyses")
public class AiAnalysisEntity {
    @Id
    @Column(name = "validation_result_id")
    UUID evaluationId;
    @Version
    Long revision;
    UUID attemptId;
    @Enumerated(EnumType.STRING)
    Status status;
    String provider;
    String modelName;
    String promptVersion;
    String schemaVersion;
    Instant createdAt;
    Instant finishedAt;
    Long processingDurationMs;
    Integer inputTokens;
    Integer outputTokens;
    Integer thinkingTokens;
    String errorCode;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    String analysisJson;

    protected AiAnalysisEntity() {}
}
