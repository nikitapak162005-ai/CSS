package edu.css3008.purchase.handler;

import edu.css3008.purchase.domain.DuplicateRequest;
import edu.css3008.purchase.domain.PurchaseRequest;
import edu.css3008.purchase.domain.RequestId;
import edu.css3008.purchase.domain.RequestNotFound;
import edu.css3008.purchase.dto.RegisterRequest;
import edu.css3008.purchase.service.ApprovalService;
import edu.css3008.purchase.service.RegistrationService;
import edu.css3008.purchase.service.TokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.SQLException;

import static edu.css3008.purchase.handler.WebSlice.requester;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The Lab 4 contract, now called with a REQUESTER token.
 */
@WebMvcTest(PurchaseRequestController.class)
class PurchaseRequestControllerTest {
    private static final String PATH = "/api/v1/purchase-requests";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegistrationService registration;
    @MockitoBean
    private ApprovalService approvals;
    @MockitoBean
    private TokenService tokens;
    @MockitoBean
    private AuthenticationManager authentication;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void validBodyReturns201WithLocationAndTheDraft() throws Exception {
        when(registration.register(any())).thenAnswer(call -> call.getArgument(0, RegisterRequest.class).toDomain());

        mvc.perform(post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON)
                        .content(body("PR-19", "Monitors for room 3")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString(PATH + "/")))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.businessKey").value("PR-19"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.title").value("Monitors for room 3"))
                .andExpect(jsonPath("$.*", hasSize(4)));
        verify(registration).register(any());
    }

    @Test
    void createWithoutTokenIs401AndTheServiceDoesNotRun() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body("PR-19", "Monitors")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(registration);
    }

    @Test
    void locationEndsWithTheCreatedId() throws Exception {
        PurchaseRequest created = PurchaseRequest.draft(RequestId.newId(), "PR-19", "Monitors for room 3");
        when(registration.register(any())).thenReturn(created);

        mvc.perform(post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON)
                        .content(body("PR-19", "Monitors for room 3")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith(PATH + "/" + created.id().value())))
                .andExpect(jsonPath("$.id").value(created.id().value().toString()));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "title is empty         | PR-19 | ''        | title must not be blank",
            "title is only spaces   | PR-19 | '   '     | title must not be blank",
            "business key is empty  | ''    | Monitors  | business key must not be blank"
    })
    void invalidBodyReturns400AndTheServiceDoesNotRun(String caseName, String businessKey, String title,
                                                        String message) throws Exception {
        mvc.perform(post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(businessKey, title)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.*", hasSize(3)));
        verifyNoInteractions(registration);
    }

    @Test
    void titleOf121CharactersReturns400() throws Exception {
        mvc.perform(post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON)
                        .content(body("PR-19", "a".repeat(121))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.message").value("title size must be between 0 and 120"));
        verifyNoInteractions(registration);
    }

    @Test
    void titleOf120CharactersIsCreatedInFull() throws Exception {
        String title = "a".repeat(120);
        when(registration.register(any())).thenAnswer(call -> call.getArgument(0, RegisterRequest.class).toDomain());

        mvc.perform(post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON).content(body("PR-19", title)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.title").value(title));
    }

    @Test
    void duplicateBusinessKeyReturns409() throws Exception {
        when(registration.register(any()))
                .thenThrow(new DuplicateRequest("PR-19", new SQLException("unique violation", "23505")));

        mvc.perform(post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON)
                        .content(body("PR-19", "Monitors")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"))
                .andExpect(jsonPath("$.message", containsString("PR-19")))
                .andExpect(jsonPath("$.*", hasSize(3)));
    }

    @Test
    void existingIdReturns200() throws Exception {
        PurchaseRequest stored = PurchaseRequest.draft(RequestId.newId(), "PR-19", "Monitors for room 3");
        when(registration.require(stored.id())).thenReturn(stored);

        mvc.perform(get(PATH + "/" + stored.id().value()).with(requester()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(stored.id().value().toString()))
                .andExpect(jsonPath("$.businessKey").value("PR-19"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.title").value("Monitors for room 3"));
    }

    @Test
    void missingIdReturns404() throws Exception {
        RequestId id = RequestId.newId();
        when(registration.require(id)).thenThrow(new RequestNotFound(id));

        mvc.perform(get(PATH + "/" + id.value()).with(requester()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.*", hasSize(3)));
    }

    @Test
    void businessKeyInThePathReturns400() throws Exception {
        mvc.perform(get(PATH + "/PR-19").with(requester()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.message").value("id must be a UUID"));
        verifyNoInteractions(registration);
    }

    @Test
    void correlationHeaderIsRepeatedInTheErrorBody() throws Exception {
        mvc.perform(post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-Id", "lab4-check-1").content(body("PR-19", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.correlationId").value("lab4-check-1"));
    }

    @Test
    void bodyThatIsNotJsonReturns400() throws Exception {
        mvc.perform(post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.message").value("body must be JSON"));
        verifyNoInteractions(registration);
    }

    @Test
    void wrongContentTypeReturns415() throws Exception {
        mvc.perform(post(PATH).with(requester()).contentType(MediaType.TEXT_PLAIN).content("PR-19"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED"));
        verifyNoInteractions(registration);
    }

    @Test
    void unexpectedFailureReturns500WithoutInternalDetails() throws Exception {
        when(registration.register(any())).thenThrow(new IllegalStateException("secret connection detail"));

        mvc.perform(post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON)
                        .content(body("PR-19", "Monitors")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL"))
                .andExpect(jsonPath("$.message").value("unexpected error"))
                .andExpect(content().string(not(containsString("secret"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))))
                .andExpect(jsonPath("$.*", hasSize(3)));
    }

    private static String body(String businessKey, String title) {
        return """
                {"businessKey":"%s","title":"%s"}
                """.formatted(businessKey, title);
    }
}
