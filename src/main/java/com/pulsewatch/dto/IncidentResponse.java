package com.pulsewatch.dto;

import com.pulsewatch.entity.IncidentStatus;
import java.time.Instant;

/**
 * Response payload describing a downtime incident for a monitored endpoint.
 */
public record IncidentResponse(
        Long id,
        Long monitorId,
        String monitorName,
        String monitorUrl,
        IncidentStatus status,
        Instant startedAt,
        Instant resolvedAt,
        long durationSeconds,
        String failureReason
) {
}
