package com.premisefold.controller;

import com.premisefold.ai.AnalysisFailure;
import com.premisefold.ai.GeminiSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {
    private final String application;
    private final JdbcTemplate jdbc;
    private final GeminiSettings gemini;

    public HealthController(@Value("${spring.application.name}") String application,
                            JdbcTemplate jdbc, GeminiSettings gemini) {
        this.application = application;
        this.jdbc = jdbc;
        this.gemini = gemini;
    }

    @GetMapping("/api/v1/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "application", application);
    }

    @GetMapping("/api/v1/health/ready")
    public Map<String, String> ready() {
        // Exercise the same connection pool as history. Storage failures use the normal API handler.
        jdbc.queryForObject("SELECT 1", Integer.class);
        String configuration;
        try {
            gemini.requireReady();
            configuration = "CONFIGURED";
        } catch (AnalysisFailure failure) {
            configuration = failure.kind() == AnalysisFailure.Kind.DISABLED ? "DISABLED" : "MISCONFIGURED";
        }
        return Map.of("database", "UP", "gemini", configuration);
    }
}
