package com.pulsewatch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HttpHealthCheckerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-10T15:00:00Z");

    @Mock
    private HttpClient httpClient;

    private HttpHealthChecker healthChecker;

    @BeforeEach
    void setUp() {
        healthChecker = new HttpHealthChecker(httpClient, Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    @SuppressWarnings("unchecked")
    void checkReturnsSuccessFor2xxResponse() throws Exception {
        HttpResponse<Object> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        HealthCheckOutcome outcome = healthChecker.check("https://example.com/health", 5);

        assertThat(outcome.checkedAt()).isEqualTo(FIXED_NOW);
        assertThat(outcome.success()).isTrue();
        assertThat(outcome.httpStatus()).isEqualTo(200);
        assertThat(outcome.responseTimeMs()).isGreaterThanOrEqualTo(0L);
        assertThat(outcome.errorMessage()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void checkReturnsFailureFor5xxResponse() throws Exception {
        HttpResponse<Object> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(503);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        HealthCheckOutcome outcome = healthChecker.check("https://example.com/health", 5);

        assertThat(outcome.success()).isFalse();
        assertThat(outcome.httpStatus()).isEqualTo(503);
        assertThat(outcome.errorMessage()).isEqualTo("HTTP status 503");
    }

    @Test
    @SuppressWarnings("unchecked")
    void checkHandlesTimeoutException() throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new HttpTimeoutException("request timed out"));

        HealthCheckOutcome outcome = healthChecker.check("https://slow.example.com", 3);

        assertThat(outcome.success()).isFalse();
        assertThat(outcome.httpStatus()).isNull();
        assertThat(outcome.errorMessage()).isEqualTo("Request timed out after 3s");
    }

    @Test
    @SuppressWarnings("unchecked")
    void checkHandlesConnectionIoException() throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("Connection refused"));

        HealthCheckOutcome outcome = healthChecker.check("https://down.example.com", 5);

        assertThat(outcome.success()).isFalse();
        assertThat(outcome.httpStatus()).isNull();
        assertThat(outcome.errorMessage()).contains("IOException").contains("Connection refused");
    }

    @Test
    @SuppressWarnings("unchecked")
    void checkHandlesInterruptedExceptionAndRestoresInterruptFlag() throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new InterruptedException("interrupted"));

        try {
            HealthCheckOutcome outcome = healthChecker.check("https://example.com", 5);
            assertThat(outcome.success()).isFalse();
            assertThat(outcome.httpStatus()).isNull();
            assertThat(outcome.errorMessage()).isEqualTo("Health check interrupted");
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
