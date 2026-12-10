package com.pulsewatch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsewatch.dto.MonitorRequest;
import com.pulsewatch.dto.MonitorResponse;
import com.pulsewatch.dto.MonitorStatsResponse;
import com.pulsewatch.entity.MonitorStatus;
import com.pulsewatch.entity.MonitoredEndpoint;
import com.pulsewatch.exception.DuplicateResourceException;
import com.pulsewatch.exception.ResourceNotFoundException;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import com.pulsewatch.repository.MonitoringResultRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MonitorServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-10T14:00:00Z");

    @Mock
    private MonitoredEndpointRepository endpointRepository;

    @Mock
    private MonitoringResultRepository resultRepository;

    @Mock
    private IncidentService incidentService;

    private MonitorService monitorService;

    @BeforeEach
    void setUp() {
        monitorService = new MonitorService(
                endpointRepository,
                resultRepository,
                incidentService,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void createMonitorAppliesDefaultsAndSavesEndpoint() {
        MonitorRequest request = new MonitorRequest(" Docs ", " https://docs.example.com ", null, null, null, null);
        when(endpointRepository.existsByUrlIgnoreCase("https://docs.example.com")).thenReturn(false);
        when(endpointRepository.save(any(MonitoredEndpoint.class))).thenAnswer(inv -> {
            MonitoredEndpoint saved = inv.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        MonitorResponse response = monitorService.createMonitor(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Docs");
        assertThat(response.url()).isEqualTo("https://docs.example.com");
        assertThat(response.checkIntervalSeconds()).isEqualTo(MonitorService.DEFAULT_CHECK_INTERVAL_SECONDS);
        assertThat(response.timeoutSeconds()).isEqualTo(MonitorService.DEFAULT_TIMEOUT_SECONDS);
        assertThat(response.failureThreshold()).isEqualTo(MonitorService.DEFAULT_FAILURE_THRESHOLD);
        assertThat(response.enabled()).isTrue();
        assertThat(response.status()).isEqualTo(MonitorStatus.UNKNOWN);
    }

    @Test
    void createMonitorThrowsDuplicateExceptionWhenUrlExists() {
        MonitorRequest request = new MonitorRequest("API", "https://api.example.com", 60, 5, 3, true);
        when(endpointRepository.existsByUrlIgnoreCase("https://api.example.com")).thenReturn(true);

        assertThatThrownBy(() -> monitorService.createMonitor(request))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void updateMonitorResetsStateAndResolvesIncidentWhenUrlChanges() {
        MonitoredEndpoint existing = new MonitoredEndpoint();
        existing.setId(4L);
        existing.setName("Old API");
        existing.setUrl("https://old.example.com/health");
        existing.setStatus(MonitorStatus.DOWN);
        existing.setConsecutiveFailures(3);
        existing.setLastError("HTTP status 500");
        existing.setLastHttpStatus(500);
        existing.setLastResponseTimeMs(120L);
        existing.setLastCheckedAt(FIXED_NOW.minusSeconds(60));

        when(endpointRepository.findById(4L)).thenReturn(Optional.of(existing));
        when(endpointRepository.existsByUrlIgnoreCaseAndIdNot("https://new.example.com/health", 4L)).thenReturn(false);
        when(endpointRepository.save(any(MonitoredEndpoint.class))).thenAnswer(inv -> inv.getArgument(0));

        MonitorResponse updated = monitorService.updateMonitor(
                4L,
                new MonitorRequest("New API", "https://new.example.com/health", 30, 5, 2, true)
        );

        assertThat(updated.status()).isEqualTo(MonitorStatus.UNKNOWN);
        assertThat(updated.consecutiveFailures()).isZero();
        assertThat(updated.lastCheckedAt()).isNull();
        assertThat(updated.lastError()).isNull();
        verify(incidentService).resolveOpenIncident(existing, FIXED_NOW);
    }

    @Test
    void getMonitorStatsComputesUptimeAndLatencyMetrics() {
        MonitoredEndpoint endpoint = new MonitoredEndpoint();
        endpoint.setId(7L);
        endpoint.setName("Billing");
        endpoint.setUrl("https://billing.example.com");
        endpoint.setStatus(MonitorStatus.UP);
        endpoint.setEnabled(true);
        endpoint.setLastCheckedAt(FIXED_NOW);

        when(endpointRepository.findById(7L)).thenReturn(Optional.of(endpoint));
        when(resultRepository.countByEndpointId(7L)).thenReturn(8L);
        when(resultRepository.countByEndpointIdAndSuccessTrue(7L)).thenReturn(7L);
        when(resultRepository.findAverageResponseTimeMsByEndpointId(7L)).thenReturn(112.345);
        when(resultRepository.findMinResponseTimeMsByEndpointId(7L)).thenReturn(45L);
        when(resultRepository.findMaxResponseTimeMsByEndpointId(7L)).thenReturn(310L);

        MonitorStatsResponse stats = monitorService.getMonitorStats(7L);

        assertThat(stats.totalChecks()).isEqualTo(8L);
        assertThat(stats.successfulChecks()).isEqualTo(7L);
        assertThat(stats.failedChecks()).isEqualTo(1L);
        assertThat(stats.uptimePercentage()).isEqualTo(87.5);
        assertThat(stats.averageResponseTimeMs()).isEqualTo(112.35);
        assertThat(stats.minResponseTimeMs()).isEqualTo(45L);
        assertThat(stats.maxResponseTimeMs()).isEqualTo(310L);
    }

    @Test
    void setMonitorEnabledUpdatesFlag() {
        MonitoredEndpoint endpoint = new MonitoredEndpoint();
        endpoint.setId(3L);
        endpoint.setEnabled(true);
        when(endpointRepository.findById(3L)).thenReturn(Optional.of(endpoint));
        when(endpointRepository.save(any(MonitoredEndpoint.class))).thenAnswer(inv -> inv.getArgument(0));

        MonitorResponse updated = monitorService.setMonitorEnabled(3L, false);

        assertThat(updated.enabled()).isFalse();
        verify(endpointRepository).save(endpoint);
    }

    @Test
    void getMonitorThrowsNotFoundWhenMissing() {
        when(endpointRepository.findById(55L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> monitorService.getMonitor(55L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
