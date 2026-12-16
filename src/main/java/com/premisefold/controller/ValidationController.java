package com.premisefold.controller;

import com.premisefold.dto.EvaluationCriteriaResponse;
import com.premisefold.dto.StartupValidationRequest;
import com.premisefold.dto.StartupValidationResponse;
import com.premisefold.service.ValidationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/validation")
public class ValidationController {
    private final ValidationService service;

    public ValidationController(ValidationService service) {
        this.service = service;
    }

    @GetMapping("/criteria")
    public EvaluationCriteriaResponse criteria() {
        return service.criteria();
    }

    @PostMapping("/evaluate")
    public StartupValidationResponse evaluate(@Valid @RequestBody StartupValidationRequest request) {
        return service.evaluate(request);
    }
}
