package com.pulsewatch.scheduler;

import com.pulsewatch.service.MonitoringEngineService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically triggers scheduled health checks for due monitors.
 */
@Component
public class MonitoringScheduler {

    private final MonitoringEngineService monitoringEngineService;

    public MonitoringScheduler(MonitoringEngineService monitoringEngineService) {
        this.monitoringEngineService = monitoringEngineService;
    }

    @Scheduled(fixedDelayString = "${pulsewatch.monitoring.scheduler-interval-ms:5000}")
    public void pollMonitors() {
        monitoringEngineService.runScheduledChecks();
    }
}
