package com.premisefold.controller;

import com.premisefold.dto.EvaluationCriteriaResponse;
import com.premisefold.dto.StartupValidationRequest;
import com.premisefold.dto.StartupValidationResponse;
import com.premisefold.dto.ValidationExample;
import com.premisefold.dto.ValidationHistory;
import com.premisefold.exception.InvalidInputException;
import com.premisefold.service.ValidationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/validation")
public class ValidationController {
    // Keep reserved words out of ID routing so an unsupported verb still returns 405.
    private static final String BY_ID = "/{id:(?!evaluate$|history$|criteria$|example$).+}";
    private final ValidationService service;

    public ValidationController(ValidationService service) {
        this.service = service;
    }

    @GetMapping("/criteria")
    public EvaluationCriteriaResponse criteria() {
        return service.criteria();
    }

    @GetMapping("/example")
    public ValidationExample example() {
        return service.example();
    }

    @PostMapping("/evaluate")
    public StartupValidationResponse evaluate(@Valid @RequestBody StartupValidationRequest request) {
        return service.evaluate(request);
    }

    @GetMapping(BY_ID)
    public StartupValidationResponse find(@PathVariable String id) {
        return service.find(parseId(id));
    }

    @GetMapping("/history")
    public ValidationHistory history(@RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "10") int size) {
        return service.history(page, size);
    }

    @DeleteMapping(BY_ID)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.delete(parseId(id));
    }

    static UUID parseId(String value) {
        if (!value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
            throw new InvalidInputException("id", "Supply a UUID in 8-4-4-4-12 format.");
        }
        return UUID.fromString(value);
    }
}
