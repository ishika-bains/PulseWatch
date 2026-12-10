package com.pulsewatch.controller;

import com.pulsewatch.dto.SystemStatusResponse;
import com.pulsewatch.service.SystemStatusService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing PulseWatch application status endpoints.
 */
@RestController
@RequestMapping("/api/status")
public class SystemStatusController {

    private final SystemStatusService systemStatusService;

    public SystemStatusController(SystemStatusService systemStatusService) {
        this.systemStatusService = systemStatusService;
    }

    @GetMapping
    public ResponseEntity<SystemStatusResponse> getStatus() {
        return ResponseEntity.ok(systemStatusService.getSystemStatus());
    }
}
