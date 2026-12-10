package com.pulsewatch.dto;

import java.time.Instant;

/**
 * Response payload describing overall PulseWatch system and monitoring status.
 */
public record SystemStatusResponse(
        String application,
        String status,
        String javaVersion,
        Instant timestamp,
        long totalMonitors,
        long enabledMonitors,
        long upMonitors,
        long downMonitors,
        long unknownMonitors,
        long openIncidents,
        double overallUptimePercentage,
        double averageResponseTimeMs
) {
}
