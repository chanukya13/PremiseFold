package com.premisefold.ai;

import com.premisefold.dto.StartupValidationResponse;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

import java.util.HashMap;
import java.util.Set;
import java.util.regex.Pattern;

import static com.premisefold.ai.AnalysisFailure.invalid;

@Component
public final class ReportValidator {
    private static final Pattern UNSAFE = Pattern.compile(
            "(?i)[<>%\\p{Sc}]|[\\p{Cc}&&[^\\n\\r\\t]]|https?://|www\\.|```|\\b(?:percent|per cent|guaranteed success)\\b");
    private static final Pattern NUMBER = Pattern.compile("\\p{Nd}");
    private static final Pattern LABEL = Pattern.compile("(?i)\\b(?:B2B2C|B2B|B2C|B2G|C2C|D2C|P2P|2FA)\\b");
    private static final Pattern COUNT = Pattern.compile(
            "(?i)\\b(?:[1-9][0-9]*|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|"
                    + "thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty)\\b");
    private static final Set<String> PLANS = Set.of("validationMethod", "validationExperiment", "action", "mitigation");
    private static final Pattern PLAN_COUNT = Pattern.compile(
            "(?i)\\b(?:interview|survey|visit|contact|recruit|observe|shadow|invite|ask|run|collect|"
                    + "schedule|conduct|test with|pilot with|talk to|speak with)\\s+(?:at least\\s+)?"
                    + "[1-9][0-9]{0,2}(?=\\s+\\p{L})");

    private final ObjectMapper json;
    private final ObjectReader reader;
    private final Validator validator;

    public ReportValidator(ObjectMapper json, Validator validator) {
        this.json = json;
        this.validator = validator;
        this.reader = json.readerFor(AiReport.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                .with(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES);
    }

    AiReport parse(String raw, StartupValidationResponse source) {
        if (raw == null || raw.isBlank() || raw.length() > 40_000) {
            throw invalid("report", "Expected a nonempty report of at most 40000 characters.");
        }
        JsonNode root;
        try {
            root = json.readTree(raw);
        } catch (JacksonException failure) {
            throw invalid("report", "Expected one valid JSON object with no duplicate keys or trailing text.");
        }
        if (!root.isObject()) {
            throw invalid("report", "Expected a JSON object.");
        }
        AiReport report;
        try {
            report = reader.readValue(root);
        } catch (JacksonException failure) {
            throw invalid("report", "Check required fields, unexpected fields, data types and enum values.");
        }
        var violations = validator.validate(report);
        if (!violations.isEmpty()) {
            var violation = violations.iterator().next();
            throw invalid("report." + violation.getPropertyPath(), "Check the list length and required items.");
        }
        var remaining = new HashMap<String, Integer>();
        source.breakdown().forEach(row -> remaining.put(row.key(), row.rating()));
        for (var item : report.scoringCritique()) {
            if (!remaining.remove(item.factor(), item.founderRating())) {
                throw invalid("report.scoringCritique", "Each saved factor and rating must appear exactly once.");
            }
        }
        if (!remaining.isEmpty()) {
            throw invalid("report.scoringCritique", "A saved evaluation factor is missing.");
        }
        // Only build diagnostic paths after strict binding has excluded unknown property names.
        check(root, "report", "report", -1);
        return report;
    }

    private static void check(JsonNode node, String field, String path, int rating) {
        if (node.isObject()) {
            int localRating = node.has("founderRating") ? node.get("founderRating").intValue() : -1;
            node.properties().forEach(entry ->
                    check(entry.getValue(), entry.getKey(), path + "." + entry.getKey(), localRating));
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                check(node.get(i), field, path + "[" + i + "]", -1);
            }
        } else if (field.equals("founderRating")) {
            if (!node.isIntegralNumber() || !node.canConvertToInt()) {
                throw invalid(path, "Use the saved integer rating.");
            }
        } else {
            if (!node.isString() || node.stringValue().isBlank() || node.stringValue().length() > 600) {
                throw invalid(path, "Expected nonblank text of at most 600 characters.");
            }
            checkText(node.stringValue(), field, path, rating);
        }
    }

    private static void checkText(String text, String field, String path, int rating) {
        if (UNSAFE.matcher(text).find()) {
            throw invalid(path, "Remove markup, links, control codes, percentages, currency or success guarantees.");
        }
        // Inspect a copy. Never rewrite a generated claim or the founder’s score.
        String prose = LABEL.matcher(text).replaceAll(" ");
        if (field.equals("experimentTarget")) {
            if (!COUNT.matcher(prose).find()) {
                throw invalid(path, "Give a measurable proposed count for the experiment.");
            }
            return;
        }
        if (rating >= 0) {
            prose = prose.replaceAll("\\b" + rating + "(?:/| out of )10\\b", " ");
        }
        if (PLANS.contains(field)) {
            prose = PLAN_COUNT.matcher(prose).replaceAll(" ");
        }
        if (NUMBER.matcher(prose).find()) {
            throw invalid(path, "Unexpected numerical claim. Keep counts in proposed experiments.");
        }
    }
}
