package com.pulsewatch.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables Spring scheduling support for upcoming periodic monitoring jobs.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
