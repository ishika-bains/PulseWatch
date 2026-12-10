package com.pulsewatch.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Standardized REST error payload returned by {@link com.pulsewatch.exception.GlobalExceptionHandler}.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> validationErrors
) {
}
