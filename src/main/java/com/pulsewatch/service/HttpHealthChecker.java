package com.pulsewatch.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;

/**
 * Executes real HTTP GET health checks using Java's {@link HttpClient}.
 */
@Service
public class HttpHealthChecker {

    private static final String USER_AGENT = "PulseWatch-Monitor/1.0";

    private final HttpClient httpClient;
    private final Clock clock;

    public HttpHealthChecker(HttpClient httpClient, Clock clock) {
        this.httpClient = httpClient;
        this.clock = clock;
    }

    public HealthCheckOutcome check(String url, int timeoutSeconds) {
        int effectiveTimeoutSeconds = Math.max(1, timeoutSeconds);
        Instant checkedAt = clock.instant();
        long startNanos = System.nanoTime();

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(effectiveTimeoutSeconds))
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();

            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            long elapsedMs = elapsedMillis(startNanos);
            int statusCode = response.statusCode();
            boolean success = statusCode >= 200 && statusCode < 400;
            String errorMessage = success ? null : "HTTP status " + statusCode;

            return new HealthCheckOutcome(checkedAt, success, statusCode, elapsedMs, errorMessage);
        } catch (HttpTimeoutException ex) {
            return new HealthCheckOutcome(
                    checkedAt,
                    false,
                    null,
                    elapsedMillis(startNanos),
                    "Request timed out after " + effectiveTimeoutSeconds + "s"
            );
        } catch (IOException ex) {
            return new HealthCheckOutcome(
                    checkedAt,
                    false,
                    null,
                    elapsedMillis(startNanos),
                    formatIoError(ex)
            );
        } catch (IllegalArgumentException ex) {
            return new HealthCheckOutcome(
                    checkedAt,
                    false,
                    null,
                    elapsedMillis(startNanos),
                    "Invalid URL: " + ex.getMessage()
            );
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new HealthCheckOutcome(
                    checkedAt,
                    false,
                    null,
                    elapsedMillis(startNanos),
                    "Health check interrupted"
            );
        }
    }

    private long elapsedMillis(long startNanos) {
        return Math.max(0L, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos));
    }

    private String formatIoError(IOException ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        return ex.getClass().getSimpleName() + ": " + message;
    }
}
