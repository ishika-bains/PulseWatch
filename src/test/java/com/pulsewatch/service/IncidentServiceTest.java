package com.pulsewatch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsewatch.dto.IncidentResponse;
import com.pulsewatch.entity.Incident;
import com.pulsewatch.entity.IncidentStatus;
import com.pulsewatch.entity.MonitoredEndpoint;
import com.pulsewatch.exception.ResourceNotFoundException;
import com.pulsewatch.repository.IncidentRepository;
import com.pulsewatch.repository.MonitoredEndpointRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class IncidentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T18:00:00Z");

    @Mock
    private IncidentRepository incidentRepository;

    @Mock
    private MonitoredEndpointRepository endpointRepository;

    private IncidentService incidentService;

    @BeforeEach
    void setUp() {
        incidentService = new IncidentService(
                incidentRepository,
                endpointRepository,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void openIncidentIfAbsentCreatesNewOpenIncidentWhenNoneExists() {
        MonitoredEndpoint endpoint = sampleEndpoint(1L);
        when(incidentRepository.findFirstByEndpointIdAndStatusOrderByStartedAtDesc(1L, IncidentStatus.OPEN))
                .thenReturn(Optional.empty());
        when(incidentRepository.save(any(Incident.class))).thenAnswer(inv -> {
            Incident saved = inv.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        Incident created = incidentService.openIncidentIfAbsent(endpoint, NOW.minusSeconds(30), "HTTP status 503");

        assertThat(created.getId()).isEqualTo(10L);
        assertThat(created.getStatus()).isEqualTo(IncidentStatus.OPEN);
        assertThat(created.getFailureReason()).isEqualTo("HTTP status 503");
        verify(incidentRepository).save(any(Incident.class));
    }

    @Test
    void openIncidentIfAbsentDoesNotCreateDuplicateWhenOpenIncidentExists() {
        MonitoredEndpoint endpoint = sampleEndpoint(1L);
        Incident existing = new Incident();
        existing.setId(10L);
        existing.setEndpoint(endpoint);
        existing.setStatus(IncidentStatus.OPEN);
        existing.setStartedAt(NOW.minusSeconds(120));

        when(incidentRepository.findFirstByEndpointIdAndStatusOrderByStartedAtDesc(1L, IncidentStatus.OPEN))
                .thenReturn(Optional.of(existing));

        Incident result = incidentService.openIncidentIfAbsent(endpoint, NOW, "HTTP status 503");

        assertThat(result).isSameAs(existing);
        verify(incidentRepository, never()).save(any());
    }

    @Test
    void resolveOpenIncidentMarksResolvedAndComputesDuration() {
        MonitoredEndpoint endpoint = sampleEndpoint(1L);
        Incident openIncident = new Incident();
        openIncident.setId(12L);
        openIncident.setEndpoint(endpoint);
        openIncident.setStatus(IncidentStatus.OPEN);
        openIncident.setStartedAt(NOW.minusSeconds(185));

        when(incidentRepository.findFirstByEndpointIdAndStatusOrderByStartedAtDesc(1L, IncidentStatus.OPEN))
                .thenReturn(Optional.of(openIncident));

        incidentService.resolveOpenIncident(endpoint, NOW);

        assertThat(openIncident.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(openIncident.getResolvedAt()).isEqualTo(NOW);
        assertThat(openIncident.getDurationSeconds()).isEqualTo(185L);
        verify(incidentRepository).save(openIncident);
    }

    @Test
    void listIncidentsCalculatesLiveDurationForOpenIncidents() {
        MonitoredEndpoint endpoint = sampleEndpoint(1L);
        Incident openIncident = new Incident();
        openIncident.setId(5L);
        openIncident.setEndpoint(endpoint);
        openIncident.setStatus(IncidentStatus.OPEN);
        openIncident.setStartedAt(NOW.minusSeconds(90));
        openIncident.setFailureReason("Request timed out after 5s");

        when(incidentRepository.findByStatusOrderByStartedAtDesc(IncidentStatus.OPEN, PageRequest.of(0, 50)))
                .thenReturn(List.of(openIncident));

        List<IncidentResponse> responses = incidentService.listIncidents(IncidentStatus.OPEN, 50);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).durationSeconds()).isEqualTo(90L);
        assertThat(responses.get(0).monitorName()).isEqualTo("Auth API");
    }

    @Test
    void listIncidentsForMonitorThrowsNotFoundWhenMonitorMissing() {
        when(endpointRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> incidentService.listIncidentsForMonitor(99L, null, 20))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private MonitoredEndpoint sampleEndpoint(Long id) {
        MonitoredEndpoint endpoint = new MonitoredEndpoint();
        endpoint.setId(id);
        endpoint.setName("Auth API");
        endpoint.setUrl("https://auth.example.com/health");
        return endpoint;
    }
}
