package com.pulsewatch.dto;

import java.time.Instant;

/**
 * Response payload describing basic application runtime status.
 */
public record SystemStatusResponse(
        String application,
        String status,
        String javaVersion,
        Instant timestamp
) {
}
