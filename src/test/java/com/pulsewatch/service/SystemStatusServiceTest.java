package com.pulsewatch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsewatch.dto.SystemStatusResponse;
import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SystemStatusServiceTest {

    @Mock
    private Clock clock;

    @Test
    void getSystemStatusReturnsApplicationMetadataAndClockTimestamp() {
        Instant fixedInstant = Instant.parse("2026-12-10T12:00:00Z");
        when(clock.instant()).thenReturn(fixedInstant);

        SystemStatusService service = new SystemStatusService(clock, "PulseWatch");
        SystemStatusResponse response = service.getSystemStatus();

        assertThat(response.application()).isEqualTo("PulseWatch");
        assertThat(response.status()).isEqualTo("UP");
        assertThat(response.javaVersion()).isEqualTo(Runtime.version().toString());
        assertThat(response.timestamp()).isEqualTo(fixedInstant);
        verify(clock).instant();
    }
}
