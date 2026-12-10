package com.pulsewatch.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables Spring scheduling support when monitoring scheduling is active.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "pulsewatch.monitoring.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
