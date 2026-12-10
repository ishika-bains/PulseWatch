package com.pulsewatch.dto;

import com.pulsewatch.entity.MonitorStatus;
import java.time.Instant;

/**
 * Aggregated uptime and latency statistics for a monitored endpoint.
 */
public record MonitorStatsResponse(
        Long monitorId,
        String monitorName,
        String url,
        MonitorStatus currentStatus,
        boolean enabled,
        long totalChecks,
        long successfulChecks,
        long failedChecks,
        double uptimePercentage,
        double averageResponseTimeMs,
        Long minResponseTimeMs,
        Long maxResponseTimeMs,
        Instant lastCheckedAt
) {
}
