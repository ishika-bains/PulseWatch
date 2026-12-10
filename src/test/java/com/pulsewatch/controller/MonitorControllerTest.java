package com.pulsewatch.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsewatch.config.ClockConfig;
import com.pulsewatch.dto.MonitorResponse;
import com.pulsewatch.dto.MonitorStatsResponse;
import com.pulsewatch.dto.MonitoringResultResponse;
import com.pulsewatch.entity.MonitorStatus;
import com.pulsewatch.exception.DuplicateResourceException;
import com.pulsewatch.exception.ResourceNotFoundException;
import com.pulsewatch.service.MonitorService;
import com.pulsewatch.service.MonitoringEngineService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MonitorController.class)
@Import(ClockConfig.class)
class MonitorControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-10T16:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MonitorService monitorService;

    @MockitoBean
    private MonitoringEngineService monitoringEngineService;

    @Test
    void createMonitorReturnsCreatedWithLocation() throws Exception {
        MonitorResponse created = sampleMonitor(1L, true, MonitorStatus.UNKNOWN);
        when(monitorService.createMonitor(any())).thenReturn(created);

        mockMvc.perform(post("/api/monitors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Example API",
                                  "url": "https://api.example.com/health",
                                  "checkIntervalSeconds": 30,
                                  "timeoutSeconds": 5,
                                  "failureThreshold": 3
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/monitors/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Example API"))
                .andExpect(jsonPath("$.status").value("UNKNOWN"));
    }

    @Test
    void createMonitorRejectsInvalidUrlWithBadRequest() throws Exception {
        mockMvc.perform(post("/api/monitors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "",
                                  "url": "ftp://invalid.example.com",
                                  "checkIntervalSeconds": 2
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors.name").exists())
                .andExpect(jsonPath("$.validationErrors.url").exists())
                .andExpect(jsonPath("$.validationErrors.checkIntervalSeconds").exists());
    }

    @Test
    void createMonitorReturnsConflictWhenDuplicateUrl() throws Exception {
        when(monitorService.createMonitor(any()))
                .thenThrow(new DuplicateResourceException("A monitor already exists for URL: https://api.example.com/health"));

        mockMvc.perform(post("/api/monitors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Example API",
                                  "url": "https://api.example.com/health"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void listAndGetAndNotFoundBehaveCorrectly() throws Exception {
        when(monitorService.listMonitors(true)).thenReturn(List.of(sampleMonitor(1L, true, MonitorStatus.UP)));
        when(monitorService.getMonitor(99L)).thenThrow(new ResourceNotFoundException("Monitor not found with id: 99"));

        mockMvc.perform(get("/api/monitors").param("enabled", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].status").value("UP"));

        mockMvc.perform(get("/api/monitors/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void updateToggleDeleteAndAnalyticsEndpointsReturnExpectedPayloads() throws Exception {
        MonitorResponse updated = sampleMonitor(1L, false, MonitorStatus.UP);
        when(monitorService.updateMonitor(eq(1L), any())).thenReturn(updated);
        when(monitorService.setMonitorEnabled(1L, false)).thenReturn(updated);
        doNothing().when(monitorService).deleteMonitor(1L);

        MonitoringResultResponse result = new MonitoringResultResponse(10L, 1L, NOW, true, 200, 48L, null);
        when(monitorService.getMonitorHistory(1L, 50)).thenReturn(List.of(result));
        when(monitoringEngineService.triggerImmediateCheck(1L)).thenReturn(result);

        MonitorStatsResponse stats = new MonitorStatsResponse(
                1L, "Example API", "https://api.example.com/health",
                MonitorStatus.UP, true, 10L, 9L, 1L, 90.0, 55.2, 30L, 110L, NOW
        );
        when(monitorService.getMonitorStats(1L)).thenReturn(stats);

        mockMvc.perform(put("/api/monitors/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Example API",
                                  "url": "https://api.example.com/health",
                                  "checkIntervalSeconds": 60,
                                  "timeoutSeconds": 5,
                                  "failureThreshold": 3,
                                  "enabled": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(patch("/api/monitors/1/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(get("/api/monitors/1/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].httpStatus").value(200))
                .andExpect(jsonPath("$[0].responseTimeMs").value(48));

        mockMvc.perform(get("/api/monitors/1/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uptimePercentage").value(90.0))
                .andExpect(jsonPath("$.totalChecks").value(10));

        mockMvc.perform(post("/api/monitors/1/check"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(delete("/api/monitors/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void malformedJsonTypeMismatchAndUnsupportedMethodReturnProperHttpStatuses() throws Exception {
        mockMvc.perform(post("/api/monitors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/monitors/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(delete("/api/monitors"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }

    private MonitorResponse sampleMonitor(Long id, boolean enabled, MonitorStatus status) {
        return new MonitorResponse(
                id,
                "Example API",
                "https://api.example.com/health",
                30,
                5,
                3,
                enabled,
                status,
                0,
                NOW,
                48L,
                200,
                null,
                NOW,
                NOW
        );
    }
}
