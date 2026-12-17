package com.premisefold.dto;

import com.premisefold.validation.InputValidator;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record StartupValidationRequest(
        @NotBlank @Size(max = 120) String startupName,
        @NotBlank @Size(max = 2000) String problem,
        @NotBlank @Size(max = 2000) String solution,
        @NotBlank @Size(max = 500) String targetCustomers,
        @NotBlank @Size(max = 100) String country,
        @NotBlank @Size(max = 100) String industry,
        @NotBlank @Size(max = 500) String revenueModel,
        @NotNull Map<String, @NotNull @Min(InputValidator.MIN_RATING)
                @Max(InputValidator.MAX_RATING) Integer> ratings) {
}
