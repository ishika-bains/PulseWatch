package com.pulsewatch.controller;

import com.pulsewatch.dto.MonitorEnabledRequest;
import com.pulsewatch.dto.MonitorRequest;
import com.pulsewatch.dto.MonitorResponse;
import com.pulsewatch.dto.MonitorStatsResponse;
import com.pulsewatch.dto.MonitoringResultResponse;
import com.pulsewatch.service.MonitorService;
import com.pulsewatch.service.MonitoringEngineService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST controller for managing website/API monitors, viewing history and statistics,
 * and triggering on-demand health checks.
 */
@RestController
@RequestMapping("/api/monitors")
public class MonitorController {

    private final MonitorService monitorService;
    private final MonitoringEngineService monitoringEngineService;

    public MonitorController(
            MonitorService monitorService,
            MonitoringEngineService monitoringEngineService
    ) {
        this.monitorService = monitorService;
        this.monitoringEngineService = monitoringEngineService;
    }

    @PostMapping
    public ResponseEntity<MonitorResponse> createMonitor(@Valid @RequestBody MonitorRequest request) {
        MonitorResponse created = monitorService.createMonitor(request);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    public ResponseEntity<List<MonitorResponse>> listMonitors(
            @RequestParam(required = false) Boolean enabled
    ) {
        return ResponseEntity.ok(monitorService.listMonitors(enabled));
    }

    @GetMapping("/{id}")
    public ResponseEntity<MonitorResponse> getMonitor(@PathVariable Long id) {
        return ResponseEntity.ok(monitorService.getMonitor(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<MonitorResponse> updateMonitor(
            @PathVariable Long id,
            @Valid @RequestBody MonitorRequest request
    ) {
        return ResponseEntity.ok(monitorService.updateMonitor(id, request));
    }

    @PatchMapping("/{id}/enabled")
    public ResponseEntity<MonitorResponse> setMonitorEnabled(
            @PathVariable Long id,
            @Valid @RequestBody MonitorEnabledRequest request
    ) {
        return ResponseEntity.ok(monitorService.setMonitorEnabled(id, request.enabled()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteMonitor(@PathVariable Long id) {
        monitorService.deleteMonitor(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<MonitoringResultResponse>> getMonitorHistory(
            @PathVariable Long id,
            @RequestParam(defaultValue = "50") int limit
    ) {
        return ResponseEntity.ok(monitorService.getMonitorHistory(id, limit));
    }

    @GetMapping("/{id}/stats")
    public ResponseEntity<MonitorStatsResponse> getMonitorStats(@PathVariable Long id) {
        return ResponseEntity.ok(monitorService.getMonitorStats(id));
    }

    @PostMapping("/{id}/check")
    public ResponseEntity<MonitoringResultResponse> triggerCheck(@PathVariable Long id) {
        return ResponseEntity.ok(monitoringEngineService.triggerImmediateCheck(id));
    }
}
