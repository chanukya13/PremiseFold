package com.premisefold.ai;

import com.premisefold.dto.StartupValidationResponse;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Component
public class StartupAnalysisPrompt {
    static final String TEMPLATE = "startup-analysis-v2";
    static final String SCHEMA = "startup-analysis-schema-v2";

    public record Request(String instructions, String input, Map<?, ?> schema) {}

    private final ObjectMapper json;
    private final String instructions;
    private final Map<?, ?> schema;

    public StartupAnalysisPrompt(ObjectMapper json) throws IOException {
        this.json = json;
        instructions = resource(TEMPLATE + ".txt");
        schema = json.readValue(resource(SCHEMA + ".json"), Map.class);
    }

    private static String resource(String name) throws IOException {
        return new ClassPathResource("prompts/" + name).getContentAsString(StandardCharsets.UTF_8);
    }

    Request build(StartupValidationResponse saved) {
        var founder = Map.of("startupName", saved.startupName(), "problem", saved.problem(),
                "solution", saved.solution(), "targetCustomers", saved.targetCustomers(),
                "country", saved.country(), "industry", saved.industry(), "revenueModel", saved.revenueModel());
        var scoring = Map.of("score", saved.score(), "classification", saved.classification(),
                "methodologyVersion", saved.methodologyVersion(), "breakdown", saved.breakdown(),
                "ratingsSource", saved.ratingsSource(), "limitations", saved.limitations());
        String data = json.writeValueAsString(Map.of("founder", founder, "deterministic", scoring,
                "independentEvidence", "NOT_PROVIDED"));
        return new Request(instructions, data, schema);
    }
}
