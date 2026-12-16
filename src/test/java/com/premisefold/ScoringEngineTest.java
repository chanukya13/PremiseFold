package com.premisefold;

import com.premisefold.app.Main;
import com.premisefold.enums.EvaluationFactor;
import com.premisefold.enums.ValidationCategory;
import com.premisefold.model.ScoreBreakdown;
import com.premisefold.model.StartupIdea;
import com.premisefold.model.ValidationInput;
import com.premisefold.model.ValidationResult;
import com.premisefold.service.ScoringEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.premisefold.enums.EvaluationFactor.*;
import static org.junit.jupiter.api.Assertions.*;

class ScoringEngineTest {
    private final ScoringEngine engine = new ScoringEngine();
    private final StartupIdea idea = new StartupIdea(
            "MediQueue", "Patients experience long waiting times at clinics.",
            "A digital appointment booking and queue management platform.",
            "Small and medium-sized clinics", "India", "Healthcare software",
            "Monthly subscription paid by clinics.");

    private Map<EvaluationFactor, Integer> uniformRatings(int rating) {
        Map<EvaluationFactor, Integer> ratings = new EnumMap<>(EvaluationFactor.class);
        for (EvaluationFactor factor : EvaluationFactor.values()) {
            ratings.put(factor, rating);
        }
        return ratings;
    }

    private void assertInvalid(ValidationInput input, String messagePart) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.evaluate(input));
        assertTrue(error.getMessage().contains(messagePart), error::getMessage);
    }

    @Test
    void evaluatesMediQueueInFactorOrder() {
        Map<EvaluationFactor, Integer> ratings = Map.of(
                PROBLEM_SEVERITY, 9, MARKET_DEMAND, 8, WILLINGNESS_TO_PAY, 7,
                COMPETITIVE_DIFFERENTIATION, 6, TECHNICAL_FEASIBILITY, 8,
                BUSINESS_MODEL_VIABILITY, 7, CUSTOMER_ACCESSIBILITY, 6, EXECUTION_READINESS, 7);

        ValidationResult result = engine.evaluate(new ValidationInput(idea, ratings));

        assertSame(idea, result.idea());
        assertEquals(75.0, result.totalScore());
        assertEquals(ValidationCategory.PROMISING, result.category());
        assertEquals("Promising but requires improvement", result.category().label());
        assertEquals(PROBLEM_SEVERITY, result.strongest());
        assertEquals(COMPETITIVE_DIFFERENTIATION, result.weakest());
        List<ScoreBreakdown> rows = result.breakdown();
        assertEquals(List.of(EvaluationFactor.values()), rows.stream().map(ScoreBreakdown::factor).toList());
        assertArrayEquals(new double[]{18, 16, 10.5, 9, 8, 7, 3, 3.5},
                rows.stream().mapToDouble(ScoreBreakdown::contribution).toArray());
        for (ScoreBreakdown row : rows) {
            assertEquals(ratings.get(row.factor()), row.rating());
            assertEquals(row.factor().weight(), row.weight());
        }
    }

    @Test
    void weightsCoverOneHundredPoints() {
        int total = 0;
        for (EvaluationFactor factor : EvaluationFactor.values()) {
            assertTrue(factor.weight() > 0);
            total += factor.weight();
        }
        assertEquals(100, total);
    }

    @ParameterizedTest
    @CsvSource({
            "0,  0,   0.0, RECONSIDER",
            "6,  5,  59.5, RECONSIDER",
            "6,  6,  60.0, PROMISING",
            "8,  7,  79.5, PROMISING",
            "8,  8,  80.0, STRONG",
            "10, 10, 100.0, STRONG"
    })
    void scoresAtAndJustBelowBoundaries(int base, int last, double score, ValidationCategory category) {
        Map<EvaluationFactor, Integer> ratings = uniformRatings(base);
        ratings.put(EXECUTION_READINESS, last);
        ValidationResult result = engine.evaluate(new ValidationInput(idea, ratings));
        assertEquals(score, result.totalScore());
        assertEquals(category, result.category());
    }

    @Test
    void classifiesBeforeDisplayRounding() {
        assertEquals(ValidationCategory.RECONSIDER, ValidationCategory.fromScore(Math.nextDown(60.0)));
        assertEquals(ValidationCategory.PROMISING, ValidationCategory.fromScore(Math.nextDown(80.0)));
        assertEquals("Strong candidate for further market validation", ValidationCategory.STRONG.label());
        assertEquals("Reconsider key assumptions", ValidationCategory.RECONSIDER.label());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 100.01, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void rejectsImpossibleScores(double score) {
        assertThrows(IllegalArgumentException.class, () -> ValidationCategory.fromScore(score));
    }

    @Test
    void ranksByRatingAndBreaksTiesByDeclarationOrder() {
        Map<EvaluationFactor, Integer> ratings = uniformRatings(7);
        ratings.put(CUSTOMER_ACCESSIBILITY, 9);
        ratings.put(EXECUTION_READINESS, 9);
        ValidationResult result = engine.evaluate(new ValidationInput(idea, ratings));
        assertEquals(CUSTOMER_ACCESSIBILITY, result.strongest());
        assertEquals(PROBLEM_SEVERITY, result.weakest());
    }

    @Test
    void isRepeatableAndCountryNeutral() {
        Map<EvaluationFactor, Integer> ratings = uniformRatings(7);
        ValidationInput input = new ValidationInput(idea, ratings);
        ValidationResult first = engine.evaluate(input);
        assertEquals(first, engine.evaluate(new ValidationInput(idea, new HashMap<>(ratings))));
        StartupIdea other = new StartupIdea(idea.getName(), idea.getProblem(), idea.getSolution(),
                idea.getTargetCustomers(), "Canada", idea.getIndustry(), idea.getRevenueModel());
        ValidationResult second = engine.evaluate(new ValidationInput(other, ratings));
        assertEquals(first.totalScore(), second.totalScore());
        assertEquals(first.category(), second.category());
        assertEquals(first.breakdown(), second.breakdown());
    }

    @Test
    void snapshotsInputsAndResults() {
        Map<EvaluationFactor, Integer> ratings = uniformRatings(7);
        ValidationInput input = new ValidationInput(idea, ratings);
        ratings.clear();
        assertThrows(UnsupportedOperationException.class, () -> input.ratings().clear());
        ValidationResult result = engine.evaluate(input);
        assertEquals(70.0, result.totalScore());
        assertThrows(UnsupportedOperationException.class, () -> result.breakdown().clear());
        List<ScoreBreakdown> rows = new ArrayList<>(result.breakdown());
        ValidationResult copy = new ValidationResult(idea, rows, result.totalScore(), result.category(),
                result.strongest(), result.weakest());
        rows.clear();
        assertEquals(result, copy);
    }

    @Test
    void rejectsNullInputs() {
        assertInvalid(null, "input");
        assertInvalid(new ValidationInput(null, uniformRatings(7)), "idea");
        assertInvalid(new ValidationInput(idea, null), "ratings");
    }

    @ParameterizedTest
    @CsvSource({"0,name", "1,problem", "2,solution", "3,targetCustomers", "4,country", "5,industry", "6,revenueModel"})
    void rejectsMissingStartupText(int index, String field) {
        for (String missing : new String[]{null, "", " \t\n", "\u00a0"}) {
            String[] fields = {idea.getName(), idea.getProblem(), idea.getSolution(), idea.getTargetCustomers(),
                    idea.getCountry(), idea.getIndustry(), idea.getRevenueModel()};
            fields[index] = missing;
            StartupIdea invalid = new StartupIdea(fields[0], fields[1], fields[2], fields[3],
                    fields[4], fields[5], fields[6]);
            assertInvalid(new ValidationInput(invalid, uniformRatings(7)), field);
        }
    }

    @ParameterizedTest
    @EnumSource(EvaluationFactor.class)
    void rejectsMissingAndNullRatings(EvaluationFactor factor) {
        Map<EvaluationFactor, Integer> ratings = uniformRatings(7);
        ratings.remove(factor);
        assertInvalid(new ValidationInput(idea, ratings), "Missing rating for " + factor);
        ratings.put(factor, null);
        assertInvalid(new ValidationInput(idea, ratings), "Rating for " + factor);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 11, Integer.MIN_VALUE, Integer.MAX_VALUE})
    void rejectsOutOfRangeRatings(int rating) {
        Map<EvaluationFactor, Integer> ratings = uniformRatings(7);
        ratings.put(MARKET_DEMAND, rating);
        assertInvalid(new ValidationInput(idea, ratings), "MARKET_DEMAND");
    }

    // Simulate an untyped caller bypassing the normal compile-time checks.
    @SuppressWarnings("unchecked")
    private ValidationInput uncheckedInput(Map<?, ?> ratings) {
        return new ValidationInput(idea, (Map<EvaluationFactor, Integer>) ratings);
    }

    @Test
    void rejectsUnknownOrNullKeysEvenWithAllRequiredRatings() {
        for (Object key : new Object[]{"VIRALITY", null}) {
            Map<Object, Object> ratings = new HashMap<>(uniformRatings(7));
            ratings.put(key, 8);
            assertInvalid(uncheckedInput(ratings), "Unsupported evaluation factor: " + key);
        }
    }

    @Test
    void rejectsWrongRatingTypesBeforeArithmetic() {
        for (Object value : List.of("7", 7.5, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            Map<Object, Object> ratings = new HashMap<>(uniformRatings(7));
            ratings.put(PROBLEM_SEVERITY, value);
            assertInvalid(uncheckedInput(ratings), "PROBLEM_SEVERITY");
        }
    }

    @Test
    void demoUsesOneDecimalEvenWithACommaLocale() throws IOException, InterruptedException {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process demo = new ProcessBuilder(java, "-Duser.language=de", "-Duser.country=DE",
                "-cp", System.getProperty("java.class.path"), Main.class.getName())
                .redirectErrorStream(true).start();
        String output = new String(demo.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, demo.waitFor(), output);
        assertTrue(output.contains("75.0/100"), output);
        assertTrue(output.contains("10.5"), output);
        assertTrue(output.contains("Promising but requires improvement"), output);
        assertTrue(output.contains("Fictional founder-provided ratings"), output);
    }
}
