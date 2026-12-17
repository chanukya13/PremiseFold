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
import java.util.regex.Pattern;

@Component
public final class ReportValidator {
    private static final Pattern UNSAFE = Pattern.compile(
            "(?i)[<>%\\p{Cc}\\p{Sc}]|https?://|www\\.|```|\\b(?:percent|per cent|guaranteed success)\\b");
    private static final Pattern NUMBER = Pattern.compile("\\p{Nd}");

    private final ObjectMapper json;
    private final ObjectReader reader;
    private final Validator validator;

    public ReportValidator(ObjectMapper json, Validator validator) {
        this.json = json;
        this.validator = validator;
        this.reader = json.readerFor(AiReport.class)
                .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                .with(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES);
    }

    AiReport parse(String raw, StartupValidationResponse source) {
        require(raw != null && !raw.isBlank() && raw.length() <= 40_000);
        try {
            JsonNode root = json.readTree(raw);
            check(root, "", 0);
            AiReport report = reader.readValue(root);
            require(validator.validate(report).isEmpty());
            var remaining = new HashMap<String, Integer>();
            source.breakdown().forEach(row -> remaining.put(row.key(), row.rating()));
            for (var item : report.scoringCritique()) {
                require(remaining.remove(item.factor(), item.founderRating()));
            }
            require(remaining.isEmpty());
            return report;
        } catch (JacksonException failure) {
            throw new AnalysisFailure(AnalysisFailure.Kind.INVALID);
        }
    }

    private static void check(JsonNode node, String field, int depth) {
        require(depth <= 6 && node != null && !node.isNull());
        if (node.isObject()) {
            node.properties().forEach(entry -> check(entry.getValue(), entry.getKey(), depth + 1));
        } else if (node.isArray()) {
            require(node.size() >= 1 && node.size() <= 8);
            node.forEach(item -> check(item, field, depth + 1));
        } else if (field.equals("founderRating")) {
            require(node.isIntegralNumber() && node.canConvertToInt());
        } else {
            require(node.isString());
            String value = node.stringValue();
            require(!value.isBlank() && value.length() <= 600 && !UNSAFE.matcher(value).find());
            require(NUMBER.matcher(value).find() == field.equals("experimentTarget"));
        }
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new AnalysisFailure(AnalysisFailure.Kind.INVALID);
        }
    }
}
