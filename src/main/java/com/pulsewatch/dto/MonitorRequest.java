package com.pulsewatch.dto;

import com.pulsewatch.validation.ValidHttpUrl;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for creating or updating a monitored endpoint.
 */
public record MonitorRequest(
        @NotBlank(message = "Monitor name is required")
        @Size(max = 120, message = "Monitor name must not exceed 120 characters")
        String name,

        @NotBlank(message = "Endpoint URL is required")
        @Size(max = 2048, message = "Endpoint URL must not exceed 2048 characters")
        @ValidHttpUrl
        String url,

        @Min(value = 5, message = "Check interval must be at least 5 seconds")
        @Max(value = 86400, message = "Check interval must not exceed 86400 seconds")
        Integer checkIntervalSeconds,

        @Min(value = 1, message = "Timeout must be at least 1 second")
        @Max(value = 60, message = "Timeout must not exceed 60 seconds")
        Integer timeoutSeconds,

        @Min(value = 1, message = "Failure threshold must be at least 1")
        @Max(value = 20, message = "Failure threshold must not exceed 20")
        Integer failureThreshold,

        Boolean enabled
) {
}
