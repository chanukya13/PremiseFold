package com.premisefold.controller;

import com.premisefold.ai.AiAnalysisResponse;
import com.premisefold.ai.AiAnalysisService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/validation/{id}/ai-analysis")
public class AiAnalysisController {
    private final AiAnalysisService service;

    public AiAnalysisController(AiAnalysisService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<AiAnalysisResponse> generate(@PathVariable String id) {
        var result = service.generate(ValidationController.parseId(id));
        if (result.created()) {
            URI location = URI.create("/api/v1/validation/" + result.analysis().evaluationId() + "/ai-analysis");
            return ResponseEntity.created(location).body(result.analysis());
        }
        return ResponseEntity.ok(result.analysis());
    }

    @GetMapping
    public AiAnalysisResponse get(@PathVariable String id) {
        return service.get(ValidationController.parseId(id));
    }
}
