package edu.css3008.purchase.handler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.css3008.purchase.config.Application;
import edu.css3008.purchase.domain.ApprovalGateway;
import edu.css3008.purchase.service.RegistrationService;
import edu.css3008.purchase.support.IsolatedPostgres;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The whole application with real PostgreSQL, real login, and real signed tokens.
 */
@SpringBootTest(classes = Application.class)
@AutoConfigureMockMvc
class PurchaseRequestApiIT {
    private static final String PATH = "/api/v1/purchase-requests";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private RegistrationService registration;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper json;
    @MockitoBean
    private ApprovalGateway budget;

    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", IsolatedPostgres::url);
        registry.add("spring.datasource.username", IsolatedPostgres::username);
        registry.add("spring.datasource.password", IsolatedPostgres::password);
    }

    @BeforeEach
    void clearOnlyRowsInTheOwnedSchema() {
        String schema = jdbc.queryForObject("SELECT current_schema()", String.class);
        assertNotNull(schema);
        assertTrue(schema.matches("css3008_test_[a-f0-9]{32}"), "Tests must use their isolated schema");
        jdbc.update("DELETE FROM purchase_request");
    }

    @Test
    void createReadAndDuplicateKeepOneRowWithAToken() throws Exception {
        String requester = login("aliya", "requester-dev");
        String location = mvc.perform(post(PATH).header("Authorization", requester)
                        .contentType(MediaType.APPLICATION_JSON).content(body("PR-19", "Monitors for room 3")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse().getHeader("Location");
        assertNotNull(location);
        UUID id = UUID.fromString(location.substring(location.lastIndexOf('/') + 1));

        mvc.perform(get(location).header("Authorization", requester))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.title").value("Monitors for room 3"))
                .andExpect(jsonPath("$.costCenter").doesNotExist());

        mvc.perform(post(PATH).header("Authorization", requester)
                        .contentType(MediaType.APPLICATION_JSON).content(body("PR-19", "Monitors again")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
        assertEquals(1, registration.countByBusinessKey("PR-19"));
        assertEquals(id, jdbc.queryForObject(
                "SELECT id FROM purchase_request WHERE business_key = ?", UUID.class, "PR-19"));
    }

    @Test
    void anonymousCreateIs401AndStoresNothing() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body("PR-30", "Chairs")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("valid token required"));
        assertEquals(0, registration.countByBusinessKey("PR-30"));
    }

    @Test
    void blankTitleStoresNothingAndUnknownIdIs404() throws Exception {
        String requester = login("aliya", "requester-dev");
        mvc.perform(post(PATH).header("Authorization", requester)
                        .contentType(MediaType.APPLICATION_JSON).content(body("PR-21", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("title must not be blank"));
        assertEquals(0, registration.countByBusinessKey("PR-21"));

        mvc.perform(get(PATH + "/00000000-0000-0000-0000-000000000099").header("Authorization", requester))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void onlyTheApproverChangesTheStatus() throws Exception {
        String requester = login("aliya", "requester-dev");
        String approver = login("timur", "approver-dev");
        String id = json.readTree(mvc.perform(post(PATH).header("Authorization", requester)
                        .contentType(MediaType.APPLICATION_JSON).content(body("PR-40", "Laptops")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mvc.perform(post(PATH + "/" + id + "/approve").header("Authorization", requester))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("not allowed for your role"));
        assertEquals("DRAFT", statusOf(id));

        mvc.perform(post(PATH + "/" + id + "/approve"))
                .andExpect(status().isUnauthorized());
        assertEquals("DRAFT", statusOf(id));

        mvc.perform(post(PATH + "/" + id + "/approve").header("Authorization", approver))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        assertEquals("APPROVED", statusOf(id));

        mvc.perform(post(PATH + "/" + id + "/approve").header("Authorization", approver))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        assertEquals("APPROVED", statusOf(id));
    }

    @Test
    void loginIssuesABearerTokenAndMeShowsTheUser() throws Exception {
        JsonNode token = json.readTree(mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"timur\",\"password\":\"approver-dev\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andReturn().getResponse().getContentAsString());

        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token.get("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("timur"))
                .andExpect(jsonPath("$.authorities", contains("ROLE_APPROVER")));
    }

    @Test
    void wrongPasswordAndUnknownUserGetTheSame401() throws Exception {
        for (String credentials : new String[] {
                "{\"username\":\"aliya\",\"password\":\"wrong\"}",
                "{\"username\":\"nobody\",\"password\":\"requester-dev\"}"}) {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                    .andExpect(jsonPath("$.message").value("bad username or password"))
                    .andExpect(jsonPath("$.accessToken").doesNotExist());
        }
    }

    @Test
    void healthAndInfoAreOpenWithoutDetails() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.app.name").value("Purchase Request Management System"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"env", "beans", "heapdump", "shutdown", "configprops", "metrics"})
    void sensitiveActuatorEndpointsStayClosed(String endpoint) throws Exception {
        mvc.perform(get("/actuator/" + endpoint))
                .andExpect(status().isNotFound());
        mvc.perform(get("/actuator/" + endpoint).header("Authorization", login("timur", "approver-dev")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void authPageIsServedWithoutToken() throws Exception {
        mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Purchase Request Management System")))
                .andExpect(content().string(not(containsString("Please sign in"))));
        mvc.perform(get("/app.js")).andExpect(status().isOk());
        mvc.perform(get("/app.css")).andExpect(status().isOk());
    }

    @Test
    void openApiListsTheContract() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + PATH + "'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "/{id}'].get.responses['200']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "/{id}'].get.responses['404']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "/{id}/approve'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "/{id}/approve'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "/{id}/approve'].post.responses['403']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "/{id}/approve'].post.responses['422']").exists())
                .andExpect(jsonPath("$.paths['" + PATH + "/{id}/approve'].post.responses['503']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/me'].get.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/me'].get.responses['401']").exists())
                .andExpect(jsonPath("$.components.schemas.CreatePurchaseRequest.required",
                        containsInAnyOrder("businessKey", "title")))
                .andExpect(jsonPath("$.components.schemas.PurchaseRequestResponse.properties.*", hasSize(4)))
                .andExpect(jsonPath("$.components.schemas.RequestEntity").doesNotExist());
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(response).get("accessToken").asText();
    }

    private String statusOf(String id) {
        return jdbc.queryForObject("SELECT status FROM purchase_request WHERE id = ?::uuid", String.class, id);
    }

    private static String body(String businessKey, String title) {
        return """
                {"businessKey":"%s","title":"%s"}
                """.formatted(businessKey, title);
    }
}
