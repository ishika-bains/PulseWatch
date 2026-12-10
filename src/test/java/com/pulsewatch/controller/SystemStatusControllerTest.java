package com.pulsewatch.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsewatch.config.ClockConfig;
import com.pulsewatch.dto.SystemStatusResponse;
import com.pulsewatch.service.SystemStatusService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SystemStatusController.class)
@Import(ClockConfig.class)
class SystemStatusControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SystemStatusService systemStatusService;

    @Test
    void getStatusReturnsOkWithAggregatedPayload() throws Exception {
        Instant timestamp = Instant.parse("2026-12-10T12:00:00Z");
        when(systemStatusService.getSystemStatus())
                .thenReturn(new SystemStatusResponse(
                        "PulseWatch",
                        "UP",
                        "27.0.1.1",
                        timestamp,
                        5L,
                        4L,
                        3L,
                        1L,
                        1L,
                        1L,
                        92.5,
                        120.4
                ));

        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application").value("PulseWatch"))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.javaVersion").value("27.0.1.1"))
                .andExpect(jsonPath("$.timestamp").value("2026-12-10T12:00:00Z"))
                .andExpect(jsonPath("$.totalMonitors").value(5))
                .andExpect(jsonPath("$.upMonitors").value(3))
                .andExpect(jsonPath("$.downMonitors").value(1))
                .andExpect(jsonPath("$.openIncidents").value(1))
                .andExpect(jsonPath("$.overallUptimePercentage").value(92.5));
    }
}
