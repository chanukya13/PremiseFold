package com.premisefold.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record StartupValidationResponse(
        UUID id,
        Instant createdAt,
        String startupName,
        String problem,
        String solution,
        String targetCustomers,
        String country,
        String industry,
        String revenueModel,
        double score,
        String classification,
        List<Row> breakdown,
        String strongestFactor,
        String weakestFactor,
        String ratingsSource,
        String methodologyVersion,
        String limitations) {

    public record Row(String key, String label, int rating, int weight, double contribution) {
    }
}
