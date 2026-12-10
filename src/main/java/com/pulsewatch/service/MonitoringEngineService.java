package com.pulsewatch.service;

import com.pulsewatch.dto.MonitoringResultResponse;
import com.pulsewatch.entity.MonitoredEndpoint;
import com.pulsewatch.exception.DuplicateResourceException;
import com.pulsewatch.exception.ResourceNotFoundException;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Coordinates concurrent HTTP health checks across enabled monitors without overlapping checks
 * for the same endpoint.
 */
@Service
public class MonitoringEngineService {

    private static final Logger log = LoggerFactory.getLogger(MonitoringEngineService.class);

    private final MonitoredEndpointRepository endpointRepository;
    private final HttpHealthChecker healthChecker;
    private final MonitorCheckPersistenceService persistenceService;
    private final ExecutorService monitoringExecutorService;
    private final Clock clock;
    private final Set<Long> inFlightMonitorIds = ConcurrentHashMap.newKeySet();

    public MonitoringEngineService(
            MonitoredEndpointRepository endpointRepository,
            HttpHealthChecker healthChecker,
            MonitorCheckPersistenceService persistenceService,
            ExecutorService monitoringExecutorService,
            Clock clock
    ) {
        this.endpointRepository = endpointRepository;
        this.healthChecker = healthChecker;
        this.persistenceService = persistenceService;
        this.monitoringExecutorService = monitoringExecutorService;
        this.clock = clock;
    }

    /**
     * Finds all enabled monitors whose check interval has elapsed and dispatches concurrent checks.
     *
     * @return list of completion futures for the dispatched checks
     */
    public List<CompletableFuture<Void>> runScheduledChecks() {
        Instant now = clock.instant();
        List<MonitoredEndpoint> enabledMonitors = endpointRepository.findByEnabledTrue();
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (MonitoredEndpoint endpoint : enabledMonitors) {
            Long monitorId = endpoint.getId();
            if (!isDueForCheck(endpoint, now)) {
                continue;
            }
            if (!inFlightMonitorIds.add(monitorId)) {
                log.debug("Skipping check for monitor id={} because a previous check is still in flight", monitorId);
                continue;
            }

            String url = endpoint.getUrl();
            int timeoutSeconds = endpoint.getTimeoutSeconds();
            CompletableFuture<Void> future = CompletableFuture.runAsync(
                    () -> executeAndPersist(monitorId, url, timeoutSeconds),
                    monitoringExecutorService
            );
            futures.add(future);
        }
        return futures;
    }

    /**
     * Executes an immediate health check for a specific monitor regardless of its next scheduled time.
     */
    public MonitoringResultResponse triggerImmediateCheck(Long monitorId) {
        MonitoredEndpoint endpoint = endpointRepository.findById(monitorId)
                .orElseThrow(() -> new ResourceNotFoundException("Monitor not found with id: " + monitorId));

        if (!inFlightMonitorIds.add(monitorId)) {
            throw new DuplicateResourceException("A health check is already in progress for monitor id: " + monitorId);
        }

        try {
            HealthCheckOutcome outcome = healthChecker.check(endpoint.getUrl(), endpoint.getTimeoutSeconds());
            return persistenceService.recordOutcome(monitorId, outcome)
                    .orElseThrow(() -> new ResourceNotFoundException("Monitor not found with id: " + monitorId));
        } finally {
            inFlightMonitorIds.remove(monitorId);
        }
    }

    boolean isDueForCheck(MonitoredEndpoint endpoint, Instant now) {
        Instant lastCheckedAt = endpoint.getLastCheckedAt();
        if (lastCheckedAt == null) {
            return true;
        }
        Instant nextCheckAt = lastCheckedAt.plusSeconds(endpoint.getCheckIntervalSeconds());
        return !now.isBefore(nextCheckAt);
    }

    private void executeAndPersist(Long monitorId, String url, int timeoutSeconds) {
        try {
            HealthCheckOutcome outcome = healthChecker.check(url, timeoutSeconds);
            persistenceService.recordOutcome(monitorId, outcome);
        } catch (RuntimeException ex) {
            log.error("Unexpected error executing health check for monitor id={}", monitorId, ex);
        } finally {
            inFlightMonitorIds.remove(monitorId);
        }
    }
}
