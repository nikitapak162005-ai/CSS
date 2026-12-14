package edu.css3008.purchase.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.css3008.purchase.config.DownstreamConfiguration;
import edu.css3008.purchase.config.DownstreamProperties;
import edu.css3008.purchase.domain.DownstreamRejected;
import edu.css3008.purchase.domain.DownstreamUnavailable;
import edu.css3008.purchase.domain.RequestId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Uses real local sockets without a Spring context or a database.
 */
class BudgetApprovalClientTest {
    private HttpServer server;
    private ExecutorService executor;
    private URI baseUrl;
    private final AtomicInteger responseStatus = new AtomicInteger(204);
    private final AtomicInteger delayMillis = new AtomicInteger();
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> requestMethod = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<String> correlationId = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> contentType = new AtomicReference<>();

    @BeforeEach
    void startLocalBudgetService() throws IOException {
        MDC.clear();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/budget-checks", this::answerBudgetCheck);
        server.start();
        baseUrl = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopLocalBudgetService() {
        MDC.clear();
        if (server != null) {
            server.stop(0);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    @Test
    void successfulCheckSendsOnlyTheRequestIdAndRepeatsTheCorrelationHeader() throws Exception {
        RequestId id = RequestId.newId();
        MDC.put("correlationId", "budget-check-42");

        client(Duration.ofSeconds(2)).requestApproval(id);

        assertEquals(1, calls.get());
        assertEquals("POST", requestMethod.get());
        assertEquals("application/json", contentType.get());
        assertEquals("budget-check-42", correlationId.get());
        assertNull(authorization.get(), "The caller's bearer token must not be sent to the budget service");
        JsonNode body = new ObjectMapper().readTree(requestBody.get());
        assertEquals(1, body.size());
        assertEquals(id.value().toString(), body.get("requestId").asText());
    }

    @Test
    void oneSecondResponseExceedsTheTwoHundredMillisecondReadTimeout() {
        delayMillis.set(1000);

        DownstreamUnavailable failure = assertThrows(DownstreamUnavailable.class,
                () -> client(Duration.ofMillis(200)).requestApproval(RequestId.newId()));

        assertInstanceOf(ResourceAccessException.class, failure.getCause());
        assertEquals(1, calls.get(), "A timed-out POST must not be retried");
    }

    @Test
    void fast503FailsAsUnavailableAndIsPostedOnlyOnce() {
        responseStatus.set(503);

        DownstreamUnavailable failure = assertThrows(DownstreamUnavailable.class,
                () -> client(Duration.ofSeconds(2)).requestApproval(RequestId.newId()));

        RestClientResponseException response = assertInstanceOf(
                RestClientResponseException.class, failure.getCause());
        assertEquals(503, response.getStatusCode().value());
        assertEquals(1, calls.get());
    }

    @Test
    void fast400FailsAsRejectedAndIsPostedOnlyOnce() {
        responseStatus.set(400);

        DownstreamRejected failure = assertThrows(DownstreamRejected.class,
                () -> client(Duration.ofSeconds(2)).requestApproval(RequestId.newId()));

        RestClientResponseException response = assertInstanceOf(
                RestClientResponseException.class, failure.getCause());
        assertEquals(400, response.getStatusCode().value());
        assertEquals(1, calls.get());
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 502, 504})
    void throttlingAndServerFailuresAreUnavailableWithoutRetry(int status) {
        responseStatus.set(status);

        assertThrows(DownstreamUnavailable.class,
                () -> client(Duration.ofSeconds(2)).requestApproval(RequestId.newId()));

        assertEquals(1, calls.get());
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 404, 409, 422})
    void otherClientFailuresAreRejectedWithoutRetry(int status) {
        responseStatus.set(status);

        assertThrows(DownstreamRejected.class,
                () -> client(Duration.ofSeconds(2)).requestApproval(RequestId.newId()));

        assertEquals(1, calls.get());
    }

    @Test
    void redirectIsNotAcceptedAsBudgetApproval() {
        responseStatus.set(302);

        assertThrows(DownstreamRejected.class,
                () -> client(Duration.ofSeconds(2)).requestApproval(RequestId.newId()));

        assertEquals(1, calls.get());
    }

    @Test
    void refusedConnectionBecomesUnavailable() {
        server.stop(0);
        server = null;

        DownstreamUnavailable failure = assertThrows(DownstreamUnavailable.class,
                () -> client(Duration.ofSeconds(2)).requestApproval(RequestId.newId()));

        assertInstanceOf(ResourceAccessException.class, failure.getCause());
        assertEquals(0, calls.get());
    }

    private BudgetApprovalClient client(Duration timeout) {
        DownstreamProperties properties = new DownstreamProperties(baseUrl, timeout);
        return new BudgetApprovalClient(DownstreamConfiguration.buildClient(RestClient.builder(), properties));
    }

    private void answerBudgetCheck(HttpExchange exchange) throws IOException {
        calls.incrementAndGet();
        requestMethod.set(exchange.getRequestMethod());
        requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        correlationId.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
        authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
        try {
            Thread.sleep(delayMillis.get());
            exchange.sendResponseHeaders(responseStatus.get(), -1);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            exchange.close();
        }
    }
}
