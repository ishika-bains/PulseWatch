package com.pulsewatch.config;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures the shared {@link HttpClient} and managed {@link ExecutorService} for health checks.
 */
@Configuration
@EnableConfigurationProperties(MonitoringProperties.class)
public class MonitoringConfig {

    @Bean
    public HttpClient monitoringHttpClient(MonitoringProperties properties) {
        return HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(Math.max(1, properties.getConnectTimeoutSeconds())))
                .build();
    }

    @Bean(destroyMethod = "shutdown")
    public ExecutorService monitoringExecutorService(MonitoringProperties properties) {
        int poolSize = Math.max(1, properties.getPoolSize());
        ThreadFactory threadFactory = new ThreadFactory() {
            private final AtomicInteger counter = new AtomicInteger(1);

            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "pulsewatch-monitor-" + counter.getAndIncrement());
                thread.setDaemon(true);
                return thread;
            }
        };
        return Executors.newFixedThreadPool(poolSize, threadFactory);
    }
}
