package edu.css3008.purchase.handler;

import edu.css3008.purchase.config.Application;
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
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The whole application with real PostgreSQL: HTTP contract, actuator, and the OpenAPI document.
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
    void createReadAndDuplicateKeepOneRow() throws Exception {
        String location = mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(body("PR-19", "Monitors for room 3")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse().getHeader("Location");
        assertNotNull(location);
        UUID id = UUID.fromString(location.substring(location.lastIndexOf('/') + 1));

        mvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.businessKey").value("PR-19"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.title").value("Monitors for room 3"))
                .andExpect(jsonPath("$.costCenter").doesNotExist())
                .andExpect(jsonPath("$.createdAt").doesNotExist());
        assertEquals(1, registration.countByBusinessKey("PR-19"));

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body("PR-19", "Monitors again")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
        assertEquals(1, registration.countByBusinessKey("PR-19"));
        assertEquals(id, jdbc.queryForObject(
                "SELECT id FROM purchase_request WHERE business_key = ?", UUID.class, "PR-19"));

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body("PR-20", "Office desks")))
                .andExpect(status().isCreated());
        assertEquals(1, registration.countByBusinessKey("PR-19"));
        assertEquals(1, registration.countByBusinessKey("PR-20"));
    }

    @Test
    void blankTitleStoresNothingAndUnknownIdIs404() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body("PR-21", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("title must not be blank"));
        assertEquals(0, registration.countByBusinessKey("PR-21"));

        mvc.perform(get(PATH + "/00000000-0000-0000-0000-000000000099"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.*", hasSize(3)));
    }

    @Test
    void healthIsUpWithoutDetailsAndInfoNamesTheProduct() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(content().string(not(containsString("jdbc"))));
        mvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.app.name").value("Purchase Request Management System"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"env", "beans", "heapdump", "shutdown", "configprops"})
    void sensitiveActuatorEndpointsAreNotExposed(String endpoint) throws Exception {
        mvc.perform(get("/actuator/" + endpoint))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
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
                .andExpect(jsonPath("$.components.schemas.CreatePurchaseRequest.required",
                        containsInAnyOrder("businessKey", "title")))
                .andExpect(jsonPath("$.components.schemas.PurchaseRequestResponse.properties.*", hasSize(4)))
                .andExpect(jsonPath("$.components.schemas.PurchaseRequestResponse.properties.id").exists())
                .andExpect(jsonPath("$.components.schemas.PurchaseRequestResponse.properties.businessKey").exists())
                .andExpect(jsonPath("$.components.schemas.PurchaseRequestResponse.properties.status").exists())
                .andExpect(jsonPath("$.components.schemas.PurchaseRequestResponse.properties.title").exists())
                .andExpect(jsonPath("$.components.schemas.RequestEntity").doesNotExist());
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
    }

    private static String body(String businessKey, String title) {
        return """
                {"businessKey":"%s","title":"%s"}
                """.formatted(businessKey, title);
    }
}
