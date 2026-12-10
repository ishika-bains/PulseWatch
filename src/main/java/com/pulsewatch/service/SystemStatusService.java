package com.pulsewatch.service;

import com.pulsewatch.dto.SystemStatusResponse;
import com.pulsewatch.entity.IncidentStatus;
import com.pulsewatch.entity.MonitorStatus;
import com.pulsewatch.repository.IncidentRepository;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import com.pulsewatch.repository.MonitoringResultRepository;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provides application runtime metadata and aggregated monitoring status information.
 */
@Service
@Transactional(readOnly = true)
public class SystemStatusService {

    private final Clock clock;
    private final String applicationName;
    private final MonitoredEndpointRepository endpointRepository;
    private final MonitoringResultRepository resultRepository;
    private final IncidentRepository incidentRepository;

    public SystemStatusService(
            Clock clock,
            @Value("${spring.application.name:PulseWatch}") String applicationName,
            MonitoredEndpointRepository endpointRepository,
            MonitoringResultRepository resultRepository,
            IncidentRepository incidentRepository
    ) {
        this.clock = clock;
        this.applicationName = applicationName;
        this.endpointRepository = endpointRepository;
        this.resultRepository = resultRepository;
        this.incidentRepository = incidentRepository;
    }

    public SystemStatusResponse getSystemStatus() {
        long totalMonitors = endpointRepository.count();
        long enabledMonitors = endpointRepository.countByEnabledTrue();
        long upMonitors = endpointRepository.countByStatus(MonitorStatus.UP);
        long downMonitors = endpointRepository.countByStatus(MonitorStatus.DOWN);
        long unknownMonitors = endpointRepository.countByStatus(MonitorStatus.UNKNOWN);
        long openIncidents = incidentRepository.countByStatus(IncidentStatus.OPEN);

        long totalChecks = resultRepository.count();
        long successfulChecks = resultRepository.countBySuccessTrue();
        double overallUptimePercentage = totalChecks == 0
                ? 0.0
                : MonitorService.roundTwoDecimals((successfulChecks * 100.0) / totalChecks);

        Double overallAverage = resultRepository.findOverallAverageResponseTimeMs();
        double averageResponseTimeMs = overallAverage == null ? 0.0 : MonitorService.roundTwoDecimals(overallAverage);

        return new SystemStatusResponse(
                applicationName,
                "UP",
                Runtime.version().toString(),
                clock.instant(),
                totalMonitors,
                enabledMonitors,
                upMonitors,
                downMonitors,
                unknownMonitors,
                openIncidents,
                overallUptimePercentage,
                averageResponseTimeMs
        );
    }
}
