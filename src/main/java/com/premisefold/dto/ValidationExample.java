package com.premisefold.dto;

import java.util.List;

/** An illustration has no database identifier, timestamp, or AI analysis. */
public record ValidationExample(
        String startupName, String industry, String country, double score, String classification,
        List<StartupValidationResponse.Row> breakdown) {
}
