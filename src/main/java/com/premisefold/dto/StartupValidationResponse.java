package com.premisefold.dto;

import java.util.List;

public record StartupValidationResponse(
        String startupName,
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
