package com.pulsewatch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsewatch.dto.MonitoringResultResponse;
import com.pulsewatch.entity.MonitorStatus;
import com.pulsewatch.entity.MonitoredEndpoint;
import com.pulsewatch.entity.MonitoringResult;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import com.pulsewatch.repository.MonitoringResultRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MonitorCheckPersistenceServiceTest {

    @Mock
    private MonitoredEndpointRepository endpointRepository;

    @Mock
    private MonitoringResultRepository resultRepository;

    @Mock
    private IncidentService incidentService;

    @InjectMocks
    private MonitorCheckPersistenceService persistenceService;

    @Test
    void recordOutcomeSuccessResolvesDownIncidentAndMarksUp() {
        MonitoredEndpoint endpoint = createEndpoint(1L, MonitorStatus.DOWN, 3, 3);
        Instant now = Instant.parse("2026-12-10T15:10:00Z");

        when(endpointRepository.findById(1L)).thenReturn(Optional.of(endpoint));
        when(endpointRepository.save(any(MonitoredEndpoint.class))).thenAnswer(inv -> inv.getArgument(0));
        when(resultRepository.save(any(MonitoringResult.class))).thenAnswer(inv -> {
            MonitoringResult saved = inv.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        HealthCheckOutcome outcome = new HealthCheckOutcome(now, true, 200, 42L, null);
        Optional<MonitoringResultResponse> response = persistenceService.recordOutcome(1L, outcome);

        assertThat(response).isPresent();
        assertThat(response.get().id()).isEqualTo(99L);
        assertThat(response.get().success()).isTrue();
        assertThat(endpoint.getStatus()).isEqualTo(MonitorStatus.UP);
        assertThat(endpoint.getConsecutiveFailures()).isZero();
        assertThat(endpoint.getLastError()).isNull();
        verify(incidentService).resolveOpenIncident(endpoint, now);
    }

    @Test
    void recordOutcomeFailureOpensIncidentOnlyWhenThresholdReached() {
        MonitoredEndpoint endpoint = createEndpoint(2L, MonitorStatus.UP, 0, 3);
        Instant t1 = Instant.parse("2026-12-10T15:10:00Z");
        Instant t2 = Instant.parse("2026-12-10T15:11:00Z");
        Instant t3 = Instant.parse("2026-12-10T15:12:00Z");

        when(endpointRepository.findById(2L)).thenReturn(Optional.of(endpoint));
        when(endpointRepository.save(any(MonitoredEndpoint.class))).thenAnswer(inv -> inv.getArgument(0));
        when(resultRepository.save(any(MonitoringResult.class))).thenAnswer(inv -> inv.getArgument(0));

        persistenceService.recordOutcome(2L, new HealthCheckOutcome(t1, false, 500, 120L, "HTTP status 500"));
        assertThat(endpoint.getConsecutiveFailures()).isEqualTo(1);
        assertThat(endpoint.getStatus()).isEqualTo(MonitorStatus.UP);
        verify(incidentService, never()).openIncidentIfAbsent(any(), any(), any());

        persistenceService.recordOutcome(2L, new HealthCheckOutcome(t2, false, null, 5000L, "Request timed out after 5s"));
        assertThat(endpoint.getConsecutiveFailures()).isEqualTo(2);
        assertThat(endpoint.getStatus()).isEqualTo(MonitorStatus.UP);
        verify(incidentService, never()).openIncidentIfAbsent(any(), any(), any());

        persistenceService.recordOutcome(2L, new HealthCheckOutcome(t3, false, 502, 80L, "HTTP status 502"));
        assertThat(endpoint.getConsecutiveFailures()).isEqualTo(3);
        assertThat(endpoint.getStatus()).isEqualTo(MonitorStatus.DOWN);
        verify(incidentService).openIncidentIfAbsent(endpoint, t3, "HTTP status 502");
    }

    @Test
    void recordOutcomeReturnsEmptyWhenEndpointWasDeleted() {
        when(endpointRepository.findById(404L)).thenReturn(Optional.empty());

        Optional<MonitoringResultResponse> response = persistenceService.recordOutcome(
                404L,
                new HealthCheckOutcome(Instant.now(), true, 200, 10L, null)
        );

        assertThat(response).isEmpty();
        verify(resultRepository, never()).save(any());
        verify(incidentService, never()).openIncidentIfAbsent(any(), any(), any());
    }

    private MonitoredEndpoint createEndpoint(Long id, MonitorStatus status, int failures, int threshold) {
        MonitoredEndpoint endpoint = new MonitoredEndpoint();
        endpoint.setId(id);
        endpoint.setName("API");
        endpoint.setUrl("https://api.example.com");
        endpoint.setCheckIntervalSeconds(60);
        endpoint.setTimeoutSeconds(5);
        endpoint.setFailureThreshold(threshold);
        endpoint.setEnabled(true);
        endpoint.setStatus(status);
        endpoint.setConsecutiveFailures(failures);
        endpoint.setCreatedAt(Instant.parse("2026-12-10T10:00:00Z"));
        endpoint.setUpdatedAt(Instant.parse("2026-12-10T10:00:00Z"));
        return endpoint;
    }
}
