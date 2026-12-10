package com.pulsewatch.service;

import com.pulsewatch.dto.MonitoringResultResponse;
import com.pulsewatch.entity.MonitorStatus;
import com.pulsewatch.entity.MonitoredEndpoint;
import com.pulsewatch.entity.MonitoringResult;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import com.pulsewatch.repository.MonitoringResultRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists health-check outcomes, updates endpoint failure counters and availability status,
 * and triggers incident creation or resolution on state transitions.
 */
@Service
public class MonitorCheckPersistenceService {

    private static final int MAX_ERROR_LENGTH = 500;

    private final MonitoredEndpointRepository endpointRepository;
    private final MonitoringResultRepository resultRepository;
    private final IncidentService incidentService;

    public MonitorCheckPersistenceService(
            MonitoredEndpointRepository endpointRepository,
            MonitoringResultRepository resultRepository,
            IncidentService incidentService
    ) {
        this.endpointRepository = endpointRepository;
        this.resultRepository = resultRepository;
        this.incidentService = incidentService;
    }

    @Transactional
    public Optional<MonitoringResultResponse> recordOutcome(Long endpointId, HealthCheckOutcome outcome) {
        Optional<MonitoredEndpoint> existing = endpointRepository.findById(endpointId);
        if (existing.isEmpty()) {
            return Optional.empty();
        }

        MonitoredEndpoint endpoint = existing.get();
        MonitorStatus previousStatus = endpoint.getStatus();
        String truncatedError = truncate(outcome.errorMessage(), MAX_ERROR_LENGTH);

        endpoint.setLastCheckedAt(outcome.checkedAt());
        endpoint.setLastResponseTimeMs(outcome.responseTimeMs());
        endpoint.setLastHttpStatus(outcome.httpStatus());
        endpoint.setUpdatedAt(outcome.checkedAt());

        if (outcome.success()) {
            endpoint.setConsecutiveFailures(0);
            endpoint.setStatus(MonitorStatus.UP);
            endpoint.setLastError(null);
            endpointRepository.save(endpoint);

            if (previousStatus == MonitorStatus.DOWN) {
                incidentService.resolveOpenIncident(endpoint, outcome.checkedAt());
            }
        } else {
            int failures = endpoint.getConsecutiveFailures() + 1;
            endpoint.setConsecutiveFailures(failures);
            endpoint.setLastError(truncatedError);
            if (failures >= endpoint.getFailureThreshold()) {
                endpoint.setStatus(MonitorStatus.DOWN);
            }
            endpointRepository.save(endpoint);

            if (endpoint.getStatus() == MonitorStatus.DOWN) {
                incidentService.openIncidentIfAbsent(endpoint, outcome.checkedAt(), truncatedError);
            }
        }

        MonitoringResult result = new MonitoringResult();
        result.setEndpoint(endpoint);
        result.setCheckedAt(outcome.checkedAt());
        result.setSuccess(outcome.success());
        result.setHttpStatus(outcome.httpStatus());
        result.setResponseTimeMs(outcome.responseTimeMs());
        result.setErrorMessage(truncatedError);

        MonitoringResult savedResult = resultRepository.save(result);
        return Optional.of(MonitorMapper.toResultResponse(savedResult));
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
