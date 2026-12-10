package com.pulsewatch.service;

import com.pulsewatch.dto.MonitorResponse;
import com.pulsewatch.dto.MonitoringResultResponse;
import com.pulsewatch.entity.MonitoredEndpoint;
import com.pulsewatch.entity.MonitoringResult;

/**
 * Pure mapping utilities converting domain entities to REST response DTOs.
 */
final class MonitorMapper {

    private MonitorMapper() {
    }

    static MonitorResponse toMonitorResponse(MonitoredEndpoint endpoint) {
        return new MonitorResponse(
                endpoint.getId(),
                endpoint.getName(),
                endpoint.getUrl(),
                endpoint.getCheckIntervalSeconds(),
                endpoint.getTimeoutSeconds(),
                endpoint.getFailureThreshold(),
                endpoint.isEnabled(),
                endpoint.getStatus(),
                endpoint.getConsecutiveFailures(),
                endpoint.getLastCheckedAt(),
                endpoint.getLastResponseTimeMs(),
                endpoint.getLastHttpStatus(),
                endpoint.getLastError(),
                endpoint.getCreatedAt(),
                endpoint.getUpdatedAt()
        );
    }

    static MonitoringResultResponse toResultResponse(MonitoringResult result) {
        return new MonitoringResultResponse(
                result.getId(),
                result.getEndpoint().getId(),
                result.getCheckedAt(),
                result.isSuccess(),
                result.getHttpStatus(),
                result.getResponseTimeMs(),
                result.getErrorMessage()
        );
    }
}
