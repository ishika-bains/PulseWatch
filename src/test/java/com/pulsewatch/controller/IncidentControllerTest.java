package com.pulsewatch.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsewatch.config.ClockConfig;
import com.pulsewatch.dto.IncidentResponse;
import com.pulsewatch.entity.IncidentStatus;
import com.pulsewatch.exception.ResourceNotFoundException;
import com.pulsewatch.service.IncidentService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(IncidentController.class)
@Import(ClockConfig.class)
class IncidentControllerTest {

    private static final Instant START = Instant.parse("2026-12-10T17:00:00Z");
    private static final Instant END = Instant.parse("2026-12-10T17:02:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IncidentService incidentService;

    @Test
    void listIncidentsAndMonitorIncidentsReturnExpectedPayloads() throws Exception {
        IncidentResponse openIncident = new IncidentResponse(
                1L, 10L, "Billing API", "https://billing.example.com",
                IncidentStatus.OPEN, START, null, 45L, "HTTP status 500"
        );
        IncidentResponse resolvedIncident = new IncidentResponse(
                2L, 10L, "Billing API", "https://billing.example.com",
                IncidentStatus.RESOLVED, START, END, 120L, "Request timed out after 5s"
        );

        when(incidentService.listIncidents(IncidentStatus.OPEN, 100)).thenReturn(List.of(openIncident));
        when(incidentService.listIncidentsForMonitor(10L, null, 100)).thenReturn(List.of(openIncident, resolvedIncident));
        when(incidentService.getIncident(2L)).thenReturn(resolvedIncident);
        when(incidentService.getIncident(404L)).thenThrow(new ResourceNotFoundException("Incident not found with id: 404"));

        mockMvc.perform(get("/api/incidents").param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[0].durationSeconds").value(45));

        mockMvc.perform(get("/api/monitors/10/incidents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/incidents/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.durationSeconds").value(120));

        mockMvc.perform(get("/api/incidents/404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
