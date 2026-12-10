package com.pulsewatch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsewatch.dto.SystemStatusResponse;
import com.pulsewatch.entity.IncidentStatus;
import com.pulsewatch.entity.MonitorStatus;
import com.pulsewatch.repository.IncidentRepository;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import com.pulsewatch.repository.MonitoringResultRepository;
import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SystemStatusServiceTest {

    @Mock
    private Clock clock;

    @Mock
    private MonitoredEndpointRepository endpointRepository;

    @Mock
    private MonitoringResultRepository resultRepository;

    @Mock
    private IncidentRepository incidentRepository;

    @Test
    void getSystemStatusReturnsApplicationMetadataAndAggregatedStats() {
        Instant fixedInstant = Instant.parse("2026-12-10T12:00:00Z");
        when(clock.instant()).thenReturn(fixedInstant);
        when(endpointRepository.count()).thenReturn(4L);
        when(endpointRepository.countByEnabledTrue()).thenReturn(3L);
        when(endpointRepository.countByStatus(MonitorStatus.UP)).thenReturn(2L);
        when(endpointRepository.countByStatus(MonitorStatus.DOWN)).thenReturn(1L);
        when(endpointRepository.countByStatus(MonitorStatus.UNKNOWN)).thenReturn(1L);
        when(incidentRepository.countByStatus(IncidentStatus.OPEN)).thenReturn(1L);
        when(resultRepository.count()).thenReturn(10L);
        when(resultRepository.countBySuccessTrue()).thenReturn(8L);
        when(resultRepository.findOverallAverageResponseTimeMs()).thenReturn(145.678);

        SystemStatusService service = new SystemStatusService(
                clock,
                "PulseWatch",
                endpointRepository,
                resultRepository,
                incidentRepository
        );
        SystemStatusResponse response = service.getSystemStatus();

        assertThat(response.application()).isEqualTo("PulseWatch");
        assertThat(response.status()).isEqualTo("UP");
        assertThat(response.javaVersion()).isEqualTo(Runtime.version().toString());
        assertThat(response.timestamp()).isEqualTo(fixedInstant);
        assertThat(response.totalMonitors()).isEqualTo(4L);
        assertThat(response.enabledMonitors()).isEqualTo(3L);
        assertThat(response.upMonitors()).isEqualTo(2L);
        assertThat(response.downMonitors()).isEqualTo(1L);
        assertThat(response.unknownMonitors()).isEqualTo(1L);
        assertThat(response.openIncidents()).isEqualTo(1L);
        assertThat(response.overallUptimePercentage()).isEqualTo(80.0);
        assertThat(response.averageResponseTimeMs()).isEqualTo(145.68);
        verify(clock).instant();
    }
}
