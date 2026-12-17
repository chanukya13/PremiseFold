package com.premisefold.dto;

import java.util.List;

public record ValidationHistory(
        List<ValidationHistoryItem> items, int page, int size, long totalElements, int totalPages) {
}
