package com.pulsewatch.service;

import java.time.Instant;

/**
 * Immutable outcome produced by executing an HTTP health check against a target URL.
 */
public record HealthCheckOutcome(
        Instant checkedAt,
        boolean success,
        Integer httpStatus,
        long responseTimeMs,
        String errorMessage
) {
}
