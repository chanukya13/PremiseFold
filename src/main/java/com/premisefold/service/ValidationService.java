package com.premisefold.service;

import com.premisefold.dto.EvaluationCriteriaResponse;
import com.premisefold.dto.StartupValidationRequest;
import com.premisefold.dto.StartupValidationResponse;
import com.premisefold.enums.EvaluationFactor;
import com.premisefold.enums.ValidationCategory;
import com.premisefold.exception.InvalidInputException;
import com.premisefold.model.StartupIdea;
import com.premisefold.model.ValidationInput;
import com.premisefold.model.ValidationResult;
import com.premisefold.validation.InputValidator;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class ValidationService {
    private static final String VERSION = "1.0";
    private static final String LIMITATIONS = "Founder ratings are unverified. This heuristic does not predict startup success.";
    private static final Pattern WORD_BREAK = Pattern.compile("_([a-z])");
    private static final Set<String> KEYS = Arrays.stream(EvaluationFactor.values())
            .map(ValidationService::key).collect(Collectors.toUnmodifiableSet());
    private final ScoringEngine engine;

    public ValidationService(ScoringEngine engine) {
        this.engine = engine;
    }

    public EvaluationCriteriaResponse criteria() {
        var factors = Arrays.stream(EvaluationFactor.values())
                .map(f -> new EvaluationCriteriaResponse.Factor(key(f), f.label(), f.weight()))
                .toList();
        var bands = Arrays.stream(ValidationCategory.values())
                .map(c -> new EvaluationCriteriaResponse.Band(c.minimumScore(), c.label()))
                .toList();
        return new EvaluationCriteriaResponse(VERSION, InputValidator.MIN_RATING, InputValidator.MAX_RATING,
                "Sum (whole rating / 10.0) x weight for all factors.",
                "Select the first minimumScore at or below the unrounded score.", factors, bands, LIMITATIONS);
    }

    public StartupValidationResponse evaluate(StartupValidationRequest request) {
        StartupIdea idea = new StartupIdea(request.startupName(), request.problem(), request.solution(),
                request.targetCustomers(), request.country(), request.industry(), request.revenueModel());
        ValidationInput input = new ValidationInput(idea, toRatings(request.ratings()));
        ValidationResult result = engine.evaluate(input);
        var rows = result.breakdown().stream()
                .map(row -> new StartupValidationResponse.Row(key(row.factor()), row.factor().label(),
                        row.rating(), row.weight(), row.contribution()))
                .toList();
        return new StartupValidationResponse(result.idea().getName(), result.totalScore(), result.category().label(),
                rows, key(result.strongest()), key(result.weakest()), "FOUNDER_PROVIDED", VERSION, LIMITATIONS);
    }

    private static Map<EvaluationFactor, Integer> toRatings(Map<String, Integer> supplied) {
        for (String name : supplied.keySet()) {
            if (!KEYS.contains(name)) {
                throw new InvalidInputException("ratings." + name, "Unknown factor. Use the keys from criteria.");
            }
        }
        Map<EvaluationFactor, Integer> ratings = new EnumMap<>(EvaluationFactor.class);
        for (EvaluationFactor factor : EvaluationFactor.values()) {
            String name = key(factor);
            if (!supplied.containsKey(name)) {
                throw new InvalidInputException("ratings." + name, "Supply a whole-number rating for this factor.");
            }
            ratings.put(factor, supplied.get(name));
        }
        return ratings;
    }

    private static String key(EvaluationFactor factor) {
        String lower = factor.name().toLowerCase(Locale.ROOT);
        return WORD_BREAK.matcher(lower).replaceAll(match -> match.group(1).toUpperCase(Locale.ROOT));
    }
}
