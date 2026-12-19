package com.premisefold.service;

import com.premisefold.dto.EvaluationCriteriaResponse;
import com.premisefold.dto.StartupValidationRequest;
import com.premisefold.dto.StartupValidationResponse;
import com.premisefold.dto.ValidationExample;
import com.premisefold.dto.ValidationHistory;
import com.premisefold.enums.EvaluationFactor;
import com.premisefold.enums.ValidationCategory;
import com.premisefold.exception.EvaluationNotFoundException;
import com.premisefold.exception.InvalidInputException;
import com.premisefold.model.MediQueue;
import com.premisefold.model.StartupIdea;
import com.premisefold.model.ValidationInput;
import com.premisefold.model.ValidationResult;
import com.premisefold.persistence.EvaluationMapper;
import com.premisefold.persistence.ValidationResultEntity;
import com.premisefold.persistence.ValidationResultRepository;
import com.premisefold.validation.InputValidator;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ValidationService {
    private static final String VERSION = "1.0";
    private static final String LIMITATIONS = "Founder ratings are unverified. This heuristic does not predict startup success.";
    public static final int MAX_PAGE_SIZE = 50;
    private static final Set<String> KEYS = Arrays.stream(EvaluationFactor.values())
            .map(EvaluationMapper::key).collect(Collectors.toUnmodifiableSet());
    private final ScoringEngine engine;
    private final ValidationResultRepository repository;

    public ValidationService(ScoringEngine engine, ValidationResultRepository repository) {
        this.engine = engine;
        this.repository = repository;
    }

    public EvaluationCriteriaResponse criteria() {
        var factors = Arrays.stream(EvaluationFactor.values())
                .map(f -> new EvaluationCriteriaResponse.Factor(EvaluationMapper.key(f), f.label(), f.weight()))
                .toList();
        var bands = Arrays.stream(ValidationCategory.values())
                .map(c -> new EvaluationCriteriaResponse.Band(c.minimumScore(), c.label()))
                .toList();
        return new EvaluationCriteriaResponse(VERSION, InputValidator.MIN_RATING, InputValidator.MAX_RATING,
                "Sum (whole rating / 10.0) x weight for all factors.",
                "Select the first minimumScore at or below the unrounded score.", factors, bands, LIMITATIONS);
    }

    public ValidationExample example() {
        ValidationResult result = engine.evaluate(MediQueue.example());
        StartupIdea idea = result.idea();
        var rows = result.breakdown().stream()
                .map(row -> new StartupValidationResponse.Row(EvaluationMapper.key(row.factor()),
                        row.factor().label(), row.rating(), row.weight(), row.contribution()))
                .toList();
        return new ValidationExample(idea.getName(), idea.getIndustry(), idea.getCountry(),
                result.totalScore(), result.category().label(), rows);
    }

    @Transactional
    public StartupValidationResponse evaluate(StartupValidationRequest request) {
        StartupIdea idea = new StartupIdea(request.startupName(), request.problem(), request.solution(),
                request.targetCustomers(), request.country(), request.industry(), request.revenueModel());
        ValidationInput input = new ValidationInput(idea, toRatings(request.ratings()));
        ValidationResult result = engine.evaluate(input);
        var snapshot = EvaluationMapper.snapshot(result, VERSION, LIMITATIONS);
        return EvaluationMapper.response(repository.saveAndFlush(snapshot));
    }

    @Transactional(readOnly = true)
    public StartupValidationResponse find(UUID id) {
        return EvaluationMapper.response(requireSaved(id));
    }

    @Transactional(readOnly = true)
    public ValidationHistory history(int page, int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidInputException("size", "Choose a size from 1 to " + MAX_PAGE_SIZE + ".");
        }
        if (page < 0 || (long) page * size > Integer.MAX_VALUE) {
            throw new InvalidInputException("page", "Choose a nonnegative page with a smaller offset.");
        }
        var results = repository.history(PageRequest.of(page, size));
        return new ValidationHistory(results.getContent(), page, size,
                results.getTotalElements(), results.getTotalPages());
    }

    @Transactional
    public void delete(UUID id) {
        repository.delete(requireSaved(id));
        repository.flush();
    }

    private ValidationResultEntity requireSaved(UUID id) {
        return repository.findById(id).orElseThrow(EvaluationNotFoundException::new);
    }

    private static Map<EvaluationFactor, Integer> toRatings(Map<String, Integer> supplied) {
        for (String name : supplied.keySet()) {
            if (!KEYS.contains(name)) {
                throw new InvalidInputException("ratings." + name, "Unknown factor. Use the keys from criteria.");
            }
        }
        Map<EvaluationFactor, Integer> ratings = new EnumMap<>(EvaluationFactor.class);
        for (EvaluationFactor factor : EvaluationFactor.values()) {
            String name = EvaluationMapper.key(factor);
            if (!supplied.containsKey(name)) {
                throw new InvalidInputException("ratings." + name, "Supply a whole-number rating for this factor.");
            }
            ratings.put(factor, supplied.get(name));
        }
        return ratings;
    }
}
