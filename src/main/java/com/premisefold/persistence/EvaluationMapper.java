package com.premisefold.persistence;

import com.premisefold.dto.StartupValidationResponse;
import com.premisefold.enums.EvaluationFactor;
import com.premisefold.model.ScoreBreakdown;
import com.premisefold.model.StartupIdea;
import com.premisefold.model.ValidationResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.regex.Pattern;

public final class EvaluationMapper {
    private static final Pattern WORD_BREAK = Pattern.compile("_([a-z])");

    private EvaluationMapper() {
    }

    public static String key(EvaluationFactor factor) {
        String lower = factor.name().toLowerCase(Locale.ROOT);
        return WORD_BREAK.matcher(lower).replaceAll(match -> match.group(1).toUpperCase(Locale.ROOT));
    }

    public static ValidationResultEntity snapshot(ValidationResult result, String version, String limitations) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        StartupIdea source = result.idea();
        var idea = new StartupIdeaEntity();
        idea.name = source.getName();
        idea.problem = source.getProblem();
        idea.solution = source.getSolution();
        idea.targetCustomers = source.getTargetCustomers();
        idea.country = source.getCountry();
        idea.industry = source.getIndustry();
        idea.revenueModel = source.getRevenueModel();
        idea.createdAt = now;

        var saved = new ValidationResultEntity();
        saved.idea = idea;
        saved.score = BigDecimal.valueOf(result.totalScore());
        saved.classification = result.category().label();
        saved.strongestFactor = key(result.strongest());
        saved.weakestFactor = key(result.weakest());
        saved.ratingsSource = "FOUNDER_PROVIDED";
        saved.methodologyVersion = version;
        saved.limitations = limitations;
        saved.createdAt = now;

        for (ScoreBreakdown row : result.breakdown()) {
            var detail = new FactorSnapshot();
            detail.key = key(row.factor());
            detail.label = row.factor().label();
            detail.position = saved.breakdown.size();
            detail.rating = row.rating();
            detail.weight = row.weight();
            detail.contribution = BigDecimal.valueOf(row.contribution());
            saved.breakdown.add(detail);
        }
        return saved;
    }

    public static StartupValidationResponse response(ValidationResultEntity saved) {
        var idea = saved.idea;
        var rows = saved.breakdown.stream()
                .map(row -> new StartupValidationResponse.Row(
                        row.key, row.label, row.rating, row.weight, row.contribution.doubleValue()))
                .toList();
        return new StartupValidationResponse(saved.id, saved.createdAt, idea.name, idea.problem, idea.solution,
                idea.targetCustomers, idea.country, idea.industry, idea.revenueModel, saved.score.doubleValue(),
                saved.classification, rows, saved.strongestFactor, saved.weakestFactor,
                saved.ratingsSource, saved.methodologyVersion, saved.limitations);
    }
}
