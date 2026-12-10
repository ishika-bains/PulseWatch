package com.pulsewatch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsewatch.dto.MonitoringResultResponse;
import com.pulsewatch.entity.MonitorStatus;
import com.pulsewatch.entity.MonitoredEndpoint;
import com.pulsewatch.exception.DuplicateResourceException;
import com.pulsewatch.exception.ResourceNotFoundException;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MonitoringEngineServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T16:00:00Z");

    @Mock
    private MonitoredEndpointRepository endpointRepository;

    @Mock
    private HttpHealthChecker healthChecker;

    @Mock
    private MonitorCheckPersistenceService persistenceService;

    private ExecutorService executorService;
    private MonitoringEngineService engineService;

    @BeforeEach
    void setUp() {
        executorService = Executors.newFixedThreadPool(4);
        engineService = new MonitoringEngineService(
                endpointRepository,
                healthChecker,
                persistenceService,
                executorService,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @AfterEach
    void tearDown() {
        executorService.shutdownNow();
    }

    @Test
    void runScheduledChecksDispatchesOnlyDueMonitorsConcurrently() {
        MonitoredEndpoint dueNeverChecked = buildEndpoint(1L, "https://one.example.com", 60, null);
        MonitoredEndpoint dueExpired = buildEndpoint(2L, "https://two.example.com", 30, NOW.minusSeconds(35));
        MonitoredEndpoint notDueYet = buildEndpoint(3L, "https://three.example.com", 60, NOW.minusSeconds(20));

        when(endpointRepository.findByEnabledTrue()).thenReturn(List.of(dueNeverChecked, dueExpired, notDueYet));
        HealthCheckOutcome okOutcome = new HealthCheckOutcome(NOW, true, 200, 25L, null);
        when(healthChecker.check(any(), eq(5))).thenReturn(okOutcome);
        when(persistenceService.recordOutcome(any(), eq(okOutcome))).thenReturn(Optional.empty());

        List<CompletableFuture<Void>> futures = engineService.runScheduledChecks();
        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();

        assertThat(futures).hasSize(2);
        verify(healthChecker).check("https://one.example.com", 5);
        verify(healthChecker).check("https://two.example.com", 5);
        verify(healthChecker, times(2)).check(any(), eq(5));
        verify(persistenceService).recordOutcome(1L, okOutcome);
        verify(persistenceService).recordOutcome(2L, okOutcome);
    }

    @Test
    void runScheduledChecksSkipsMonitorWhenPreviousCheckIsStillInFlight() throws Exception {
        MonitoredEndpoint slowMonitor = buildEndpoint(10L, "https://slow.example.com", 5, null);
        when(endpointRepository.findByEnabledTrue()).thenReturn(List.of(slowMonitor));

        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);
        HealthCheckOutcome okOutcome = new HealthCheckOutcome(NOW, true, 200, 100L, null);

        when(healthChecker.check("https://slow.example.com", 5)).thenAnswer(inv -> {
            startedLatch.countDown();
            releaseLatch.await(5, TimeUnit.SECONDS);
            return okOutcome;
        });

        List<CompletableFuture<Void>> firstRun = engineService.runScheduledChecks();
        assertThat(startedLatch.await(5, TimeUnit.SECONDS)).isTrue();

        List<CompletableFuture<Void>> overlappingRun = engineService.runScheduledChecks();
        assertThat(firstRun).hasSize(1);
        assertThat(overlappingRun).isEmpty();

        when(endpointRepository.findById(10L)).thenReturn(Optional.of(slowMonitor));
        assertThatThrownBy(() -> engineService.triggerImmediateCheck(10L))
                .isInstanceOf(DuplicateResourceException.class);

        releaseLatch.countDown();
        CompletableFuture.allOf(firstRun.toArray(CompletableFuture[]::new)).join();

        verify(healthChecker, times(1)).check("https://slow.example.com", 5);
    }

    @Test
    void triggerImmediateCheckExecutesAndPersistsOutcome() {
        MonitoredEndpoint monitor = buildEndpoint(5L, "https://api.example.com", 60, null);
        HealthCheckOutcome outcome = new HealthCheckOutcome(NOW, true, 204, 19L, null);
        MonitoringResultResponse expected = new MonitoringResultResponse(77L, 5L, NOW, true, 204, 19L, null);

        when(endpointRepository.findById(5L)).thenReturn(Optional.of(monitor));
        when(healthChecker.check("https://api.example.com", 5)).thenReturn(outcome);
        when(persistenceService.recordOutcome(5L, outcome)).thenReturn(Optional.of(expected));

        MonitoringResultResponse result = engineService.triggerImmediateCheck(5L);

        assertThat(result).isEqualTo(expected);
    }

    @Test
    void triggerImmediateCheckThrowsNotFoundForMissingMonitor() {
        when(endpointRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> engineService.triggerImmediateCheck(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private MonitoredEndpoint buildEndpoint(Long id, String url, int intervalSeconds, Instant lastCheckedAt) {
        MonitoredEndpoint endpoint = new MonitoredEndpoint();
        endpoint.setId(id);
        endpoint.setName("Monitor " + id);
        endpoint.setUrl(url);
        endpoint.setCheckIntervalSeconds(intervalSeconds);
        endpoint.setTimeoutSeconds(5);
        endpoint.setFailureThreshold(3);
        endpoint.setEnabled(true);
        endpoint.setStatus(MonitorStatus.UNKNOWN);
        endpoint.setLastCheckedAt(lastCheckedAt);
        return endpoint;
    }
}
