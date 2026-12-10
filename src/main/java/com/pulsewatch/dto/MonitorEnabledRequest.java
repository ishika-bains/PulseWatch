package com.pulsewatch.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for enabling or disabling monitoring on an endpoint.
 */
public record MonitorEnabledRequest(
        @NotNull(message = "Enabled flag is required")
        Boolean enabled
) {
}
