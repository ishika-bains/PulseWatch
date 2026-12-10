package com.pulsewatch.dto;

import com.pulsewatch.entity.MonitorStatus;
import java.time.Instant;

/**
 * Response payload describing a configured website/API monitor and its latest check state.
 */
public record MonitorResponse(
        Long id,
        String name,
        String url,
        int checkIntervalSeconds,
        int timeoutSeconds,
        int failureThreshold,
        boolean enabled,
        MonitorStatus status,
        int consecutiveFailures,
        Instant lastCheckedAt,
        Long lastResponseTimeMs,
        Integer lastHttpStatus,
        String lastError,
        Instant createdAt,
        Instant updatedAt
) {
}
