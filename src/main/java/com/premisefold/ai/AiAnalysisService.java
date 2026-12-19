package com.premisefold.ai;

import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class AiAnalysisService {
    public record Generation(boolean created, AiAnalysisResponse analysis) {}

    private final AiAnalysisStore store;
    private final StartupAnalysisPrompt prompt;
    private final GeminiClient gemini;
    private final ReportValidator validator;

    public AiAnalysisService(AiAnalysisStore store, StartupAnalysisPrompt prompt,
                             GeminiClient gemini, ReportValidator validator) {
        this.store = store;
        this.prompt = prompt;
        this.gemini = gemini;
        this.validator = validator;
    }

    public AiAnalysisResponse get(UUID evaluationId) {
        return store.get(evaluationId);
    }

    public Generation generate(UUID evaluationId) {
        var claim = store.begin(evaluationId);
        var attempt = claim.analysis();
        if (attempt.status() == AiAnalysisResponse.Status.COMPLETED) {
            return new Generation(false, attempt);
        }
        long start = System.nanoTime();
        GeminiClient.Reply reply = null;
        AiReport report;
        try {
            reply = gemini.generate(prompt.build(claim.source()));
            report = validator.parse(reply.text(), claim.source());
        } catch (AnalysisFailure failure) {
            store.finish(attempt, reply, null, failure.kind(), elapsed(start));
            throw failure;
        }
        return new Generation(true, store.finish(attempt, reply, report, null, elapsed(start)));
    }

    private static long elapsed(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
