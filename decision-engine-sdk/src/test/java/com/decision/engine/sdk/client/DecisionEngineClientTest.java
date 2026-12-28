package com.decision.engine.sdk.client;

import com.decision.engine.sdk.config.SdkConfig;
import com.decision.engine.sdk.exception.DecisionEngineSdkException;
import com.decision.engine.sdk.model.DecisionResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DecisionEngineClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;
    private String baseUrl;
    private final AtomicReference<HttpHandler> responder = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private final AtomicReference<String> lastUserAgent = new AtomicReference<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            lastPath.set(exchange.getRequestURI().getPath());
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastUserAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
            try {
                responder.get().handle(exchange);
            } catch (Exception e) {
                exchange.sendResponseHeaders(500, -1);
            } finally {
                exchange.close();
            }
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void executeDecisionSendsRequestAndReturnsResultMap() throws Exception {
        responder.set(exchange -> respond(exchange, 200,
                "{\"requestId\":\"req-1\",\"status\":\"SUCCESS\",\"result\":{\"approved\":true}}"));
        DecisionEngineClient client = client(0);

        Map<String, Object> result = client.executeDecision(7L, "req-1", Map.of("amount", 100));

        assertThat(result).containsEntry("approved", true);
        assertThat(lastPath.get()).isEqualTo("/api/v1/decision/execute/7");
        JsonNode request = objectMapper.readTree(lastBody.get());
        assertThat(request.get("requestId").asText()).isEqualTo("req-1");
        assertThat(request.get("inputParams").get("amount").asInt()).isEqualTo(100);
        assertThat(request.has("environment")).isFalse();
    }

    @Test
    void sendsAuthorizationAndEnvironmentWhenConfigured() throws Exception {
        responder.set(exchange -> respond(exchange, 200,
                "{\"requestId\":\"req-1\",\"status\":\"SUCCESS\",\"result\":{}}"));
        DecisionEngineClient client = new DecisionEngineClient(SdkConfig.builder()
                .apiUrl(baseUrl)
                .authToken("token-123")
                .defaultEnvironment("test")
                .userAgent("test-agent/1.0")
                .maxRetries(0)
                .build());

        client.executeDecision(1L, "req-1", Map.of());

        assertThat(lastAuth.get()).isEqualTo("Bearer token-123");
        assertThat(lastUserAgent.get()).isEqualTo("test-agent/1.0");
        assertThat(objectMapper.readTree(lastBody.get()).get("environment").asText())
                .isEqualTo("test");
    }

    @Test
    void retriesTransientServerErrorsWithSameRequestId() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        responder.set(exchange -> {
            if (calls.incrementAndGet() < 3) {
                respond(exchange, 503, "{\"errorCode\":\"INFRASTRUCTURE_UNAVAILABLE\"}");
            } else {
                respond(exchange, 200,
                        "{\"requestId\":\"req-retry\",\"status\":\"SUCCESS\",\"result\":{\"ok\":true}}");
            }
        });
        DecisionEngineClient client = client(3);

        Map<String, Object> result = client.executeDecision(1L, "req-retry", Map.of());

        assertThat(result).containsEntry("ok", true);
        assertThat(calls.get()).isEqualTo(3);
        assertThat(objectMapper.readTree(lastBody.get()).get("requestId").asText())
                .isEqualTo("req-retry");
    }

    @Test
    void doesNotRetryClientErrors() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        responder.set(exchange -> {
            calls.incrementAndGet();
            respond(exchange, 400,
                    "{\"status\":\"FAILED\",\"errorCode\":\"INVALID_REQUEST\",\"errorMessage\":\"bad request\"}");
        });
        DecisionEngineClient client = client(3);

        assertThatThrownBy(() -> client.executeDecision(1L, "req-bad", Map.of()))
                .isInstanceOf(DecisionEngineSdkException.class)
                .satisfies(error -> {
                    DecisionEngineSdkException sdk = (DecisionEngineSdkException) error;
                    assertThat(sdk.getHttpStatus()).isEqualTo(400);
                    assertThat(sdk.getErrorCode()).isEqualTo("INVALID_REQUEST");
                    assertThat(sdk.getMessage()).isEqualTo("bad request");
                });
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void throwsWhenRetriesAreExhausted() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        responder.set(exchange -> {
            calls.incrementAndGet();
            respond(exchange, 502, "bad gateway");
        });
        DecisionEngineClient client = client(2);

        assertThatThrownBy(() -> client.executeDecision(1L, "req-502", Map.of()))
                .isInstanceOf(DecisionEngineSdkException.class)
                .satisfies(error -> assertThat(((DecisionEngineSdkException) error).getHttpStatus())
                        .isEqualTo(502));
        assertThat(calls.get()).isEqualTo(3);
    }

    @Test
    void failedDecisionWithHttp200IsSurfacedAsSdkException() throws Exception {
        responder.set(exchange -> respond(exchange, 200,
                "{\"requestId\":\"req-1\",\"status\":\"FAILED\","
                        + "\"errorCode\":\"RULE_EXECUTION_FAILED\","
                        + "\"errorMessage\":\"rule 'r1' execution failed\"}"));
        DecisionEngineClient client = client(0);

        assertThatThrownBy(() -> client.executeDecision(1L, "req-1", Map.of()))
                .isInstanceOf(DecisionEngineSdkException.class)
                .satisfies(error -> {
                    DecisionEngineSdkException sdk = (DecisionEngineSdkException) error;
                    assertThat(sdk.getErrorCode()).isEqualTo("RULE_EXECUTION_FAILED");
                    assertThat(sdk.getHttpStatus()).isEqualTo(200);
                });
    }

    @Test
    void transportFailureAfterRetriesIsReportedAsTransportError() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        DecisionEngineClient client = new DecisionEngineClient(SdkConfig.builder()
                .apiUrl("http://127.0.0.1:" + closedPort)
                .connectTimeout(200)
                .readTimeout(200)
                .maxRetries(1)
                .retryInterval(1)
                .build());

        assertThatThrownBy(() -> client.executeDecision(1L, "req-down", Map.of()))
                .isInstanceOf(DecisionEngineSdkException.class)
                .satisfies(error -> {
                    DecisionEngineSdkException sdk = (DecisionEngineSdkException) error;
                    assertThat(sdk.getErrorCode()).isEqualTo("TRANSPORT_ERROR");
                    assertThat(sdk.getHttpStatus()).isNull();
                });
    }

    @Test
    void readTimeoutIsEnforced() throws Exception {
        responder.set(exchange -> {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200,
                    "{\"requestId\":\"slow\",\"status\":\"SUCCESS\",\"result\":{}}");
        });
        DecisionEngineClient client = new DecisionEngineClient(SdkConfig.builder()
                .apiUrl(baseUrl)
                .connectTimeout(500)
                .readTimeout(100)
                .maxRetries(0)
                .retryInterval(1)
                .build());

        long start = System.nanoTime();
        assertThatThrownBy(() -> client.executeDecision(1L, "slow", Map.of()))
                .isInstanceOf(DecisionEngineSdkException.class)
                .satisfies(error -> assertThat(((DecisionEngineSdkException) error).getErrorCode())
                        .isEqualTo("TRANSPORT_ERROR"));
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertThat(elapsedMs).isLessThan(450);
    }

    @Test
    void asyncSubmissionAccepts202() throws Exception {
        responder.set(exchange -> respond(exchange, 202,
                "{\"requestId\":\"async-1\",\"status\":\"PROCESSING\"}"));
        DecisionEngineClient client = client(0);

        client.executeDecisionAsync(3L, "async-1", Map.of("age", 25));

        assertThat(lastPath.get()).isEqualTo("/api/v1/decision/execute-async/3");
    }

    @Test
    void getDecisionResultReturnsTypedModelAndNullOn404() throws Exception {
        responder.set(exchange -> respond(exchange, 200,
                "{\"requestId\":\"req-1\",\"projectId\":3,\"environment\":\"prod\","
                        + "\"status\":\"PROCESSING\",\"durationMs\":0}"));
        DecisionEngineClient client = client(0);

        DecisionResult processing = client.getDecisionResult("req-1");

        assertThat(processing.requestId()).isEqualTo("req-1");
        assertThat(processing.projectId()).isEqualTo(3L);
        assertThat(processing.isTerminal()).isFalse();
        assertThat(lastPath.get()).isEqualTo("/api/v1/decision/result/req-1");

        responder.set(exchange -> respond(exchange, 404,
                "{\"errorCode\":\"DECISION_RESULT_NOT_FOUND\"}"));
        assertThat(client.getDecisionResult("missing")).isNull();
    }

    private DecisionEngineClient client(int maxRetries) {
        return new DecisionEngineClient(SdkConfig.builder()
                .apiUrl(baseUrl)
                .connectTimeout(1000)
                .readTimeout(1000)
                .maxRetries(maxRetries)
                .retryInterval(2)
                .build());
    }

    private void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
