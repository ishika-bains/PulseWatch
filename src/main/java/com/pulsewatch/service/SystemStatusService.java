package com.pulsewatch.service;

import com.pulsewatch.dto.SystemStatusResponse;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Provides application runtime metadata and status information.
 */
@Service
public class SystemStatusService {

    private final Clock clock;
    private final String applicationName;

    public SystemStatusService(
            Clock clock,
            @Value("${spring.application.name:PulseWatch}") String applicationName
    ) {
        this.clock = clock;
        this.applicationName = applicationName;
    }

    public SystemStatusResponse getSystemStatus() {
        return new SystemStatusResponse(
                applicationName,
                "UP",
                Runtime.version().toString(),
                clock.instant()
        );
    }
}
