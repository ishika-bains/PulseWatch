package com.pulsewatch.service;

import com.pulsewatch.dto.IncidentResponse;
import com.pulsewatch.entity.Incident;
import com.pulsewatch.entity.IncidentStatus;
import com.pulsewatch.entity.MonitoredEndpoint;
import com.pulsewatch.exception.ResourceNotFoundException;
import com.pulsewatch.repository.IncidentRepository;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages downtime incident lifecycle transitions and incident history queries.
 */
@Service
@Transactional(readOnly = true)
public class IncidentService {

    private static final int MAX_INCIDENT_LIMIT = 500;

    private final IncidentRepository incidentRepository;
    private final MonitoredEndpointRepository endpointRepository;
    private final Clock clock;

    public IncidentService(
            IncidentRepository incidentRepository,
            MonitoredEndpointRepository endpointRepository,
            Clock clock
    ) {
        this.incidentRepository = incidentRepository;
        this.endpointRepository = endpointRepository;
        this.clock = clock;
    }

    @Transactional
    public Incident openIncidentIfAbsent(MonitoredEndpoint endpoint, Instant startedAt, String failureReason) {
        return incidentRepository
                .findFirstByEndpointIdAndStatusOrderByStartedAtDesc(endpoint.getId(), IncidentStatus.OPEN)
                .orElseGet(() -> {
                    Incident incident = new Incident();
                    incident.setEndpoint(endpoint);
                    incident.setStatus(IncidentStatus.OPEN);
                    incident.setStartedAt(startedAt);
                    incident.setFailureReason(failureReason);
                    return incidentRepository.save(incident);
                });
    }

    @Transactional
    public void resolveOpenIncident(MonitoredEndpoint endpoint, Instant resolvedAt) {
        incidentRepository
                .findFirstByEndpointIdAndStatusOrderByStartedAtDesc(endpoint.getId(), IncidentStatus.OPEN)
                .ifPresent(incident -> {
                    incident.setStatus(IncidentStatus.RESOLVED);
                    incident.setResolvedAt(resolvedAt);
                    long durationSeconds = Math.max(0L, Duration.between(incident.getStartedAt(), resolvedAt).getSeconds());
                    incident.setDurationSeconds(durationSeconds);
                    incidentRepository.save(incident);
                });
    }

    public List<IncidentResponse> listIncidents(IncidentStatus status, int limit) {
        Pageable pageable = createPageable(limit);
        List<Incident> incidents = status == null
                ? incidentRepository.findAllByOrderByStartedAtDesc(pageable)
                : incidentRepository.findByStatusOrderByStartedAtDesc(status, pageable);

        return incidents.stream()
                .map(this::toIncidentResponse)
                .toList();
    }

    public List<IncidentResponse> listIncidentsForMonitor(Long monitorId, IncidentStatus status, int limit) {
        Pageable pageable = createPageable(limit);
        if (!endpointRepository.existsById(monitorId)) {
            throw new ResourceNotFoundException("Monitor not found with id: " + monitorId);
        }

        List<Incident> incidents = status == null
                ? incidentRepository.findByEndpointIdOrderByStartedAtDesc(monitorId, pageable)
                : incidentRepository.findByEndpointIdAndStatusOrderByStartedAtDesc(monitorId, status, pageable);

        return incidents.stream()
                .map(this::toIncidentResponse)
                .toList();
    }

    public IncidentResponse getIncident(Long id) {
        Incident incident = incidentRepository.findWithEndpointById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found with id: " + id));
        return toIncidentResponse(incident);
    }

    private Pageable createPageable(int limit) {
        if (limit < 1 || limit > MAX_INCIDENT_LIMIT) {
            throw new IllegalArgumentException("Incident limit must be between 1 and " + MAX_INCIDENT_LIMIT);
        }
        return PageRequest.of(0, limit);
    }

    private IncidentResponse toIncidentResponse(Incident incident) {
        long durationSeconds;
        if (incident.getStatus() == IncidentStatus.RESOLVED && incident.getDurationSeconds() != null) {
            durationSeconds = incident.getDurationSeconds();
        } else {
            durationSeconds = Math.max(0L, Duration.between(incident.getStartedAt(), clock.instant()).getSeconds());
        }

        MonitoredEndpoint endpoint = incident.getEndpoint();
        return new IncidentResponse(
                incident.getId(),
                endpoint.getId(),
                endpoint.getName(),
                endpoint.getUrl(),
                incident.getStatus(),
                incident.getStartedAt(),
                incident.getResolvedAt(),
                durationSeconds,
                incident.getFailureReason()
        );
    }
}
