package com.premisefold.ai;

import com.premisefold.ai.AiAnalysisResponse.Status;
import com.premisefold.dto.StartupValidationResponse;
import com.premisefold.exception.EvaluationNotFoundException;
import com.premisefold.service.ValidationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class AiAnalysisStore {
    record Claim(StartupValidationResponse source, AiAnalysisResponse analysis) {}

    private final AiAnalysisRepository reports;
    private final ValidationService evaluations;
    private final GeminiSettings settings;
    private final GenerationLimit limit;
    private final ObjectMapper json;

    public AiAnalysisStore(AiAnalysisRepository reports, ValidationService evaluations,
                           GeminiSettings settings, GenerationLimit limit, ObjectMapper json) {
        this.reports = reports;
        this.evaluations = evaluations;
        this.settings = settings;
        this.limit = limit;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public AiAnalysisResponse get(UUID id) {
        return view(reports.findById(id).orElseThrow(() -> new AnalysisFailure(AnalysisFailure.Kind.MISSING)));
    }

    @Transactional
    public Claim begin(UUID id) {
        lock(id);
        var source = evaluations.find(id);
        var row = reports.findById(id).orElseGet(AiAnalysisEntity::new);
        if (row.status == Status.COMPLETED) {
            return new Claim(source, view(row));
        }
        Instant now = now();
        if (row.status == Status.PROCESSING && row.createdAt.plusSeconds(180).isAfter(now)) {
            throw new AnalysisFailure(AnalysisFailure.Kind.BUSY);
        }
        settings.requireReady();
        limit.acquire();
        row.evaluationId = id;
        row.attemptId = UUID.randomUUID();
        row.status = Status.PROCESSING;
        row.provider = "GEMINI";
        row.modelName = settings.model();
        row.promptVersion = StartupAnalysisPrompt.TEMPLATE;
        row.schemaVersion = StartupAnalysisPrompt.SCHEMA;
        row.createdAt = now;
        row.finishedAt = null;
        row.errorCode = null;
        row.processingDurationMs = null;
        row.inputTokens = null;
        row.outputTokens = null;
        row.thinkingTokens = null;
        return new Claim(source, view(reports.saveAndFlush(row)));
    }

    @Transactional
    public AiAnalysisResponse finish(AiAnalysisResponse attempt, GeminiClient.Reply reply, AiReport report,
                                     AnalysisFailure.Kind error, long durationMs) {
        UUID id = attempt.evaluationId();
        lock(id);
        var row = reports.findById(id).orElseThrow(EvaluationNotFoundException::new);
        if (!row.attemptId.equals(attempt.attemptId()) || row.status != Status.PROCESSING) {
            throw new AnalysisFailure(AnalysisFailure.Kind.SUPERSEDED);
        }
        row.finishedAt = now();
        row.processingDurationMs = durationMs;
        if (reply != null) {
            row.inputTokens = reply.inputTokens();
            row.outputTokens = reply.outputTokens();
            row.thinkingTokens = reply.thinkingTokens();
        }
        if (error == null) {
            row.analysisJson = json.writeValueAsString(report);
            row.status = Status.COMPLETED;
        } else {
            row.status = Status.FAILED;
            row.errorCode = error.name();
        }
        reports.flush();
        return view(row);
    }

    private void lock(UUID id) {
        reports.lockEvaluation(id).orElseThrow(EvaluationNotFoundException::new);
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private AiAnalysisResponse view(AiAnalysisEntity row) {
        AiReport report = row.analysisJson == null ? null : json.readValue(row.analysisJson, AiReport.class);
        return new AiAnalysisResponse(row.evaluationId, row.attemptId, row.status, row.provider, row.modelName,
                row.promptVersion, row.schemaVersion, row.createdAt, row.finishedAt, row.processingDurationMs,
                row.inputTokens, row.outputTokens, row.thinkingTokens, row.errorCode, report);
    }
}
