package com.pulsewatch.controller;

import com.pulsewatch.dto.IncidentResponse;
import com.pulsewatch.entity.IncidentStatus;
import com.pulsewatch.service.IncidentService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing downtime incident listing and detail endpoints.
 */
@RestController
public class IncidentController {

    private final IncidentService incidentService;

    public IncidentController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @GetMapping("/api/incidents")
    public ResponseEntity<List<IncidentResponse>> listIncidents(
            @RequestParam(required = false) IncidentStatus status,
            @RequestParam(defaultValue = "100") int limit
    ) {
        return ResponseEntity.ok(incidentService.listIncidents(status, limit));
    }

    @GetMapping("/api/incidents/{id}")
    public ResponseEntity<IncidentResponse> getIncident(@PathVariable Long id) {
        return ResponseEntity.ok(incidentService.getIncident(id));
    }

    @GetMapping("/api/monitors/{monitorId}/incidents")
    public ResponseEntity<List<IncidentResponse>> listIncidentsForMonitor(
            @PathVariable Long monitorId,
            @RequestParam(required = false) IncidentStatus status,
            @RequestParam(defaultValue = "100") int limit
    ) {
        return ResponseEntity.ok(incidentService.listIncidentsForMonitor(monitorId, status, limit));
    }
}
