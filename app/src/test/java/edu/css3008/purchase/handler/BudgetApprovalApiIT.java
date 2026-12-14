package edu.css3008.purchase.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import edu.css3008.purchase.config.Application;
import edu.css3008.purchase.support.IsolatedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real API, signed JWT, PostgreSQL transactions, and a real local downstream socket. */
@SpringBootTest(classes = Application.class)
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class BudgetApprovalApiIT {
    private static final String PATH = "/api/v1/purchase-requests";
    private static final AtomicInteger calls = new AtomicInteger();
    private static final AtomicInteger responseStatus = new AtomicInteger(204);
    private static final AtomicReference<String> outboundCorrelation = new AtomicReference<>();
    private static final ExecutorService executor = Executors.newCachedThreadPool();
    private static final HttpServer budgetServer = startBudgetServer();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper json;

    @DynamicPropertySource
    static void isolatedSettings(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", IsolatedPostgres::url);
        registry.add("spring.datasource.username", IsolatedPostgres::username);
        registry.add("spring.datasource.password", IsolatedPostgres::password);
        registry.add("app.downstream.base-url",
                () -> "http://127.0.0.1:" + budgetServer.getAddress().getPort());
    }

    @BeforeEach
    void clearOnlyOwnedRowsAndResetTheDownstream() {
        String schema = jdbc.queryForObject("SELECT current_schema()", String.class);
        assertNotNull(schema);
        assertTrue(schema.matches("css3008_test_[a-f0-9]{32}"));
        jdbc.update("DELETE FROM purchase_request");
        calls.set(0);
        responseStatus.set(204);
        outboundCorrelation.set(null);
    }

    @AfterAll
    static void stopTheDownstream() {
        budgetServer.stop(0);
        executor.shutdownNow();
    }

    @Test
    void unavailableRequiredCheckReturns503AndLeavesTheDraft(CapturedOutput output) throws Exception {
        responseStatus.set(503);
        String token = login("timur", "approver-dev");
        String title = "Private procurement description";
        String id = create(token, "PR-BUDGET-503", title);
        String correlation = "pr-budget-503";

        mvc.perform(post(PATH + "/" + id + "/approve").header("Authorization", token)
                        .header("X-Correlation-Id", correlation))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("X-Correlation-Id", correlation))
                .andExpect(jsonPath("$.code").value("DOWNSTREAM"))
                .andExpect(jsonPath("$.message").value("downstream unavailable"))
                .andExpect(jsonPath("$.correlationId").value(correlation));

        assertEquals("DRAFT", storedStatus(id));
        assertEquals(1, calls.get());
        assertEquals(correlation, outboundCorrelation.get());
        assertTrue(output.getAll().contains("correlationId=" + correlation));
        assertTrue(output.getAll().contains("Budget check unavailable"));
        assertFalse(output.getAll().contains(title));
        assertFalse(output.getAll().contains("approver-dev"));
        assertFalse(output.getAll().contains(token));
    }

    @Test
    void rejectedRequiredCheckReturns422AndLeavesTheDraft() throws Exception {
        responseStatus.set(400);
        String token = login("timur", "approver-dev");
        String id = create(token, "PR-BUDGET-422", "Office chairs");

        mvc.perform(post(PATH + "/" + id + "/approve").header("Authorization", token)
                        .header("X-Correlation-Id", "pr-budget-422"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(header().string("X-Correlation-Id", "pr-budget-422"))
                .andExpect(jsonPath("$.code").value("DOWNSTREAM_REJECTED"))
                .andExpect(jsonPath("$.message").value("downstream rejected the request"))
                .andExpect(jsonPath("$.correlationId").value("pr-budget-422"));

        assertEquals("DRAFT", storedStatus(id));
        assertEquals(1, calls.get());
        assertEquals("pr-budget-422", outboundCorrelation.get());
    }

    @Test
    void aSuccessfulApprovalCommitsAndRepeatingItDoesNotPostAgain() throws Exception {
        String token = login("timur", "approver-dev");
        String id = create(token, "PR-BUDGET-OK", "Office chairs");

        mvc.perform(post(PATH + "/" + id + "/approve").header("Authorization", token)
                        .header("X-Correlation-Id", "pr-budget-success"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "pr-budget-success"))
                .andExpect(jsonPath("$.status").value("APPROVED"));
        assertEquals("APPROVED", storedStatus(id));
        assertEquals(1, calls.get());
        assertEquals("pr-budget-success", outboundCorrelation.get());

        responseStatus.set(503);
        mvc.perform(post(PATH + "/" + id + "/approve").header("Authorization", token)
                        .header("X-Correlation-Id", "pr-budget-repeat"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "pr-budget-repeat"))
                .andExpect(jsonPath("$.status").value("APPROVED"));
        assertEquals("APPROVED", storedStatus(id));
        assertEquals(1, calls.get(), "A repeated approval must not call the budget service again");
    }

    @Test
    void theRequesterCannotCallTheBudgetServiceOrChangeTheRow() throws Exception {
        String token = login("aliya", "requester-dev");
        String id = create(token, "PR-BUDGET-FORBIDDEN", "Office chairs");

        mvc.perform(post(PATH + "/" + id + "/approve").header("Authorization", token)
                        .header("X-Correlation-Id", "pr-budget-forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("X-Correlation-Id", "pr-budget-forbidden"))
                .andExpect(jsonPath("$.correlationId").value("pr-budget-forbidden"));
        assertEquals("DRAFT", storedStatus(id));
        assertEquals(0, calls.get());
    }

    private String login(String username, String password) throws Exception {
        String credentials = json.writeValueAsString(
                java.util.Map.of("username", username, "password", password));
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asText();
    }

    private String create(String token, String key, String title) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("businessKey", key, "title", title));
        String response = mvc.perform(post(PATH).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("id").asText();
    }

    private String storedStatus(String id) {
        return jdbc.queryForObject("SELECT status FROM purchase_request WHERE id = ?",
                String.class, UUID.fromString(id));
    }

    private static HttpServer startBudgetServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(executor);
            server.createContext("/budget-checks", exchange -> {
                try {
                    exchange.getRequestBody().readAllBytes();
                    calls.incrementAndGet();
                    outboundCorrelation.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
                    exchange.sendResponseHeaders(responseStatus.get(), -1);
                } finally {
                    exchange.close();
                }
            });
            server.start();
            return server;
        } catch (IOException failure) {
            executor.shutdownNow();
            throw new IllegalStateException("Cannot start the isolated budget test server", failure);
        }
    }
}
