package com.decision.engine.sdk;

import com.decision.engine.sdk.config.SdkConfig;
import com.decision.engine.sdk.exception.DecisionEngineSdkException;
import com.decision.engine.sdk.model.DecisionResult;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DecisionEngineSdkTest {

    private HttpServer server;
    private String baseUrl;
    private final AtomicInteger polls = new AtomicInteger();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void awaitDecisionResultPollsUntilTerminal() {
        try (DecisionEngineSdk sdk = new DecisionEngineSdk(config())) {
            DecisionResult result = sdk.awaitDecisionResult(
                    "poll-1", Duration.ofSeconds(3), Duration.ofMillis(5));

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.result()).containsEntry("approved", true);
            assertThat(polls.get()).isEqualTo(3);
        }
    }

    @Test
    void awaitDecisionResultTimesOut() {
        try (DecisionEngineSdk sdk = new DecisionEngineSdk(config())) {
            assertThatThrownBy(() -> sdk.awaitDecisionResult(
                    "never", Duration.ofMillis(30), Duration.ofMillis(5)))
                    .isInstanceOf(DecisionEngineSdkException.class)
                    .hasMessageContaining("timed out");
        }
    }

    @Test
    void explicitRequestIdOverloadIsUsedForIdempotentRetries() {
        try (DecisionEngineSdk sdk = new DecisionEngineSdk(config())) {
            Map<String, Object> result = sdk.executeDecision(1L, "idem-key", Map.of("x", 1));
            assertThat(result).containsEntry("approved", true);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String body;
        int status = 200;
        if (path.endsWith("/decision/result/never")) {
            body = "{\"requestId\":\"never\",\"status\":\"PROCESSING\"}";
        } else if (path.contains("/decision/result/poll-1")) {
            if (polls.incrementAndGet() < 3) {
                body = "{\"requestId\":\"poll-1\",\"status\":\"PROCESSING\"}";
            } else {
                body = "{\"requestId\":\"poll-1\",\"status\":\"SUCCESS\",\"result\":{\"approved\":true}}";
            }
        } else {
            body = "{\"requestId\":\"idem-key\",\"status\":\"SUCCESS\",\"result\":{\"approved\":true}}";
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private SdkConfig config() {
        return SdkConfig.builder()
                .apiUrl(baseUrl)
                .connectTimeout(1000)
                .readTimeout(1000)
                .maxRetries(0)
                .retryInterval(1)
                .build();
    }
}
