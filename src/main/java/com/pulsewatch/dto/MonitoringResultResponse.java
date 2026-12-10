package com.pulsewatch.dto;

import java.time.Instant;

/**
 * Response payload representing a historical health-check result.
 */
public record MonitoringResultResponse(
        Long id,
        Long monitorId,
        Instant checkedAt,
        boolean success,
        Integer httpStatus,
        long responseTimeMs,
        String errorMessage
) {
}
