package com.premisefold.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ValidationHistoryItem(
        UUID id, String startupName, BigDecimal score, String classification, Instant createdAt) {
}
