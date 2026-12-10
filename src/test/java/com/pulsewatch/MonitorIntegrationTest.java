package com.pulsewatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsewatch.repository.MonitoredEndpointRepository;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "pulsewatch.monitoring.scheduler-enabled=false")
@AutoConfigureMockMvc
class MonitorIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MonitoredEndpointRepository endpointRepository;

    @MockitoBean
    private HttpClient httpClient;

    @BeforeEach
    void cleanDatabase() {
        endpointRepository.deleteAll();
    }

    @Test
    @SuppressWarnings("unchecked")
    void fullMonitorLifecycleTracksHealthThresholdIncidentsHistoryStatsAndStatus() throws Exception {
        MvcResult createResult = mockMvc.perform(post("/api/monitors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Payment Gateway",
                                  "url": "https://payments.example.com/health",
                                  "checkIntervalSeconds": 30,
                                  "timeoutSeconds": 3,
                                  "failureThreshold": 2
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("UNKNOWN"))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long monitorId = createdJson.get("id").asLong();

        HttpResponse<Object> okResponse = mock(HttpResponse.class);
        when(okResponse.statusCode()).thenReturn(200);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(okResponse)
                .thenThrow(new HttpTimeoutException("timed out"))
                .thenThrow(new HttpTimeoutException("timed out"))
                .thenThrow(new HttpTimeoutException("timed out"))
                .thenReturn(okResponse);

        // 1st check -> 200 OK -> UP (0 incidents)
        mockMvc.perform(post("/api/monitors/{id}/check", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 2nd check -> timeout (1 of 2 failures -> stays UP, no incident)
        mockMvc.perform(post("/api/monitors/{id}/check", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/monitors/{id}/incidents", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 3rd check -> timeout (2 of 2 failures -> transitions to DOWN and opens 1 OPEN incident)
        mockMvc.perform(post("/api/monitors/{id}/check", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/monitors/{id}", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DOWN"));

        mockMvc.perform(get("/api/incidents").param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].monitorName").value("Payment Gateway"))
                .andExpect(jsonPath("$[0].status").value("OPEN"));

        // 4th check -> timeout while already DOWN -> must NOT create a duplicate incident
        mockMvc.perform(post("/api/monitors/{id}/check", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/monitors/{id}/incidents", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // 5th check -> 200 OK -> recovers to UP and resolves incident
        mockMvc.perform(post("/api/monitors/{id}/check", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/monitors/{id}", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.consecutiveFailures").value(0));

        mockMvc.perform(get("/api/monitors/{id}/incidents", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("RESOLVED"))
                .andExpect(jsonPath("$[0].resolvedAt").isNotEmpty());

        // History should contain 5 checks; stats 2/5 = 40.0%
        mockMvc.perform(get("/api/monitors/{id}/history", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        mockMvc.perform(get("/api/monitors/{id}/stats", monitorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalChecks").value(5))
                .andExpect(jsonPath("$.successfulChecks").value(2))
                .andExpect(jsonPath("$.failedChecks").value(3))
                .andExpect(jsonPath("$.uptimePercentage").value(40.0));

        // System status aggregates monitor counts & 0 open incidents
        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMonitors").value(1))
                .andExpect(jsonPath("$.upMonitors").value(1))
                .andExpect(jsonPath("$.openIncidents").value(0))
                .andExpect(jsonPath("$.overallUptimePercentage").value(40.0));

        // Disable monitor and delete it (cascading results & incidents)
        mockMvc.perform(patch("/api/monitors/{id}/enabled", monitorId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(delete("/api/monitors/{id}", monitorId))
                .andExpect(status().isNoContent());

        assertThat(endpointRepository.count()).isZero();
    }
}
