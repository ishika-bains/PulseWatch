package com.pulsewatch.service;

import com.pulsewatch.dto.MonitorRequest;
import com.pulsewatch.dto.MonitorResponse;
import com.pulsewatch.dto.MonitorStatsResponse;
import com.pulsewatch.dto.MonitoringResultResponse;
import com.pulsewatch.entity.MonitorStatus;
import com.pulsewatch.entity.MonitoredEndpoint;
import com.pulsewatch.exception.DuplicateResourceException;
import com.pulsewatch.exception.ResourceNotFoundException;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import com.pulsewatch.repository.MonitoringResultRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service handling CRUD operations, history queries, and statistics for website/API monitors.
 */
@Service
@Transactional(readOnly = true)
public class MonitorService {

    static final int DEFAULT_CHECK_INTERVAL_SECONDS = 60;
    static final int DEFAULT_TIMEOUT_SECONDS = 5;
    static final int DEFAULT_FAILURE_THRESHOLD = 3;
    private static final int MAX_HISTORY_LIMIT = 500;

    private final MonitoredEndpointRepository endpointRepository;
    private final MonitoringResultRepository resultRepository;
    private final IncidentService incidentService;
    private final Clock clock;

    public MonitorService(
            MonitoredEndpointRepository endpointRepository,
            MonitoringResultRepository resultRepository,
            IncidentService incidentService,
            Clock clock
    ) {
        this.endpointRepository = endpointRepository;
        this.resultRepository = resultRepository;
        this.incidentService = incidentService;
        this.clock = clock;
    }

    @Transactional
    public MonitorResponse createMonitor(MonitorRequest request) {
        String normalizedUrl = request.url().trim();
        if (endpointRepository.existsByUrlIgnoreCase(normalizedUrl)) {
            throw new DuplicateResourceException("A monitor already exists for URL: " + normalizedUrl);
        }

        Instant now = clock.instant();
        MonitoredEndpoint endpoint = new MonitoredEndpoint();
        endpoint.setName(request.name().trim());
        endpoint.setUrl(normalizedUrl);
        endpoint.setCheckIntervalSeconds(valueOrDefault(request.checkIntervalSeconds(), DEFAULT_CHECK_INTERVAL_SECONDS));
        endpoint.setTimeoutSeconds(valueOrDefault(request.timeoutSeconds(), DEFAULT_TIMEOUT_SECONDS));
        endpoint.setFailureThreshold(valueOrDefault(request.failureThreshold(), DEFAULT_FAILURE_THRESHOLD));
        endpoint.setEnabled(request.enabled() == null || request.enabled());
        endpoint.setStatus(MonitorStatus.UNKNOWN);
        endpoint.setConsecutiveFailures(0);
        endpoint.setCreatedAt(now);
        endpoint.setUpdatedAt(now);

        return MonitorMapper.toMonitorResponse(endpointRepository.save(endpoint));
    }

    public List<MonitorResponse> listMonitors(Boolean enabled) {
        List<MonitoredEndpoint> endpoints = enabled == null
                ? endpointRepository.findAllByOrderByCreatedAtDesc()
                : endpointRepository.findByEnabledOrderByCreatedAtDesc(enabled);

        return endpoints.stream()
                .map(MonitorMapper::toMonitorResponse)
                .toList();
    }

    public MonitorResponse getMonitor(Long id) {
        return MonitorMapper.toMonitorResponse(findMonitorOrThrow(id));
    }

    @Transactional
    public MonitorResponse updateMonitor(Long id, MonitorRequest request) {
        MonitoredEndpoint endpoint = findMonitorOrThrow(id);
        String normalizedUrl = request.url().trim();

        if (endpointRepository.existsByUrlIgnoreCaseAndIdNot(normalizedUrl, id)) {
            throw new DuplicateResourceException("Another monitor already exists for URL: " + normalizedUrl);
        }

        Instant now = clock.instant();
        boolean urlChanged = !endpoint.getUrl().equalsIgnoreCase(normalizedUrl);

        endpoint.setName(request.name().trim());
        endpoint.setUrl(normalizedUrl);
        if (request.checkIntervalSeconds() != null) {
            endpoint.setCheckIntervalSeconds(request.checkIntervalSeconds());
        }
        if (request.timeoutSeconds() != null) {
            endpoint.setTimeoutSeconds(request.timeoutSeconds());
        }
        if (request.failureThreshold() != null) {
            endpoint.setFailureThreshold(request.failureThreshold());
        }
        if (request.enabled() != null) {
            endpoint.setEnabled(request.enabled());
        }

        if (urlChanged) {
            endpoint.setStatus(MonitorStatus.UNKNOWN);
            endpoint.setConsecutiveFailures(0);
            endpoint.setLastCheckedAt(null);
            endpoint.setLastResponseTimeMs(null);
            endpoint.setLastHttpStatus(null);
            endpoint.setLastError(null);
            incidentService.resolveOpenIncident(endpoint, now);
        }

        endpoint.setUpdatedAt(now);
        return MonitorMapper.toMonitorResponse(endpointRepository.save(endpoint));
    }

    @Transactional
    public MonitorResponse setMonitorEnabled(Long id, boolean enabled) {
        MonitoredEndpoint endpoint = findMonitorOrThrow(id);
        endpoint.setEnabled(enabled);
        endpoint.setUpdatedAt(clock.instant());
        return MonitorMapper.toMonitorResponse(endpointRepository.save(endpoint));
    }

    @Transactional
    public void deleteMonitor(Long id) {
        MonitoredEndpoint endpoint = findMonitorOrThrow(id);
        endpointRepository.delete(endpoint);
    }

    public List<MonitoringResultResponse> getMonitorHistory(Long id, int limit) {
        if (limit < 1 || limit > MAX_HISTORY_LIMIT) {
            throw new IllegalArgumentException("History limit must be between 1 and " + MAX_HISTORY_LIMIT);
        }
        findMonitorOrThrow(id);

        return resultRepository.findByEndpointIdOrderByCheckedAtDesc(id, PageRequest.of(0, limit))
                .stream()
                .map(MonitorMapper::toResultResponse)
                .toList();
    }

    public MonitorStatsResponse getMonitorStats(Long id) {
        MonitoredEndpoint endpoint = findMonitorOrThrow(id);
        long totalChecks = resultRepository.countByEndpointId(id);
        long successfulChecks = resultRepository.countByEndpointIdAndSuccessTrue(id);
        long failedChecks = totalChecks - successfulChecks;
        double uptimePercentage = totalChecks == 0
                ? 0.0
                : roundTwoDecimals((successfulChecks * 100.0) / totalChecks);

        Double averageLatency = resultRepository.findAverageResponseTimeMsByEndpointId(id);
        double averageResponseTimeMs = averageLatency == null ? 0.0 : roundTwoDecimals(averageLatency);
        Long minResponseTimeMs = resultRepository.findMinResponseTimeMsByEndpointId(id);
        Long maxResponseTimeMs = resultRepository.findMaxResponseTimeMsByEndpointId(id);

        return new MonitorStatsResponse(
                endpoint.getId(),
                endpoint.getName(),
                endpoint.getUrl(),
                endpoint.getStatus(),
                endpoint.isEnabled(),
                totalChecks,
                successfulChecks,
                failedChecks,
                uptimePercentage,
                averageResponseTimeMs,
                minResponseTimeMs,
                maxResponseTimeMs,
                endpoint.getLastCheckedAt()
        );
    }

    private MonitoredEndpoint findMonitorOrThrow(Long id) {
        return endpointRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Monitor not found with id: " + id));
    }

    private int valueOrDefault(Integer value, int defaultValue) {
        return value != null ? value : defaultValue;
    }

    static double roundTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
