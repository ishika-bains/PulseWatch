package com.pulsewatch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties controlling PulseWatch health-check execution and scheduling.
 */
@ConfigurationProperties(prefix = "pulsewatch.monitoring")
public class MonitoringProperties {

    private int poolSize = 10;
    private long schedulerIntervalMs = 5000;
    private int connectTimeoutSeconds = 10;
    private boolean schedulerEnabled = true;

    public int getPoolSize() {
        return poolSize;
    }

    public void setPoolSize(int poolSize) {
        this.poolSize = poolSize;
    }

    public long getSchedulerIntervalMs() {
        return schedulerIntervalMs;
    }

    public void setSchedulerIntervalMs(long schedulerIntervalMs) {
        this.schedulerIntervalMs = schedulerIntervalMs;
    }

    public int getConnectTimeoutSeconds() {
        return connectTimeoutSeconds;
    }

    public void setConnectTimeoutSeconds(int connectTimeoutSeconds) {
        this.connectTimeoutSeconds = connectTimeoutSeconds;
    }

    public boolean isSchedulerEnabled() {
        return schedulerEnabled;
    }

    public void setSchedulerEnabled(boolean schedulerEnabled) {
        this.schedulerEnabled = schedulerEnabled;
    }
}
