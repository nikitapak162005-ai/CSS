package edu.css3008.purchase.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.css3008.purchase.domain.DownstreamRejected;
import edu.css3008.purchase.domain.DownstreamUnavailable;
import edu.css3008.purchase.domain.PurchaseRequest;
import edu.css3008.purchase.domain.RequestId;
import edu.css3008.purchase.service.ApprovalService;
import edu.css3008.purchase.service.RegistrationService;
import edu.css3008.purchase.service.TokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;
import java.util.stream.Stream;

import static edu.css3008.purchase.handler.WebSlice.approver;
import static edu.css3008.purchase.handler.WebSlice.requester;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PurchaseRequestController.class, AuthController.class})
class CorrelationFilterTest {
    private static final String PATH = "/api/v1/purchase-requests";
    private static final String HEADER = "X-Correlation-Id";
    private static final RequestId ID = RequestId.parse("11111111-2222-3333-4444-555555555555");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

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

    @AfterEach
    void requestCorrelationDoesNotLeakToTheNextRequest() {
        String remainingId = MDC.get("correlationId");
        MDC.remove("correlationId");
        assertNull(remainingId, "The completed request must not leave its correlation id in MDC");
    }

    @Test
    void validationErrorRepeatsTheCallerIdInTheHeaderAndBody() throws Exception {
        mvc.perform(invalidCreate().header(HEADER, "purchase-4421"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HEADER, "purchase-4421"))
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.message").value("title must not be blank"))
                .andExpect(jsonPath("$.correlationId").value("purchase-4421"));

        verifyNoInteractions(registration);
    }

    @Test
    void missingHeaderCreatesOneUuidForTheHeaderAndErrorBody() throws Exception {
        MvcResult result = mvc.perform(invalidCreate())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andReturn();

        assertGeneratedIdMatchesTheBody(result);
        verifyNoInteractions(registration);
    }

    @ParameterizedTest
    @MethodSource("invalidHeaders")
    void invalidHeaderIsReplacedByOneUuidAcrossTheResponse(String suppliedId) throws Exception {
        MvcResult result = mvc.perform(invalidCreate().header(HEADER, suppliedId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andReturn();

        String generatedId = assertGeneratedIdMatchesTheBody(result);
        assertNotEquals(suppliedId, generatedId);
        verifyNoInteractions(registration);
    }

    @Test
    void anonymousRequestReceivesTheIdBeforeSecurityRejectsIt() throws Exception {
        mvc.perform(get(PATH + "/" + ID.value()).header(HEADER, "purchase-anonymous"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HEADER, "purchase-anonymous"))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("valid token required"))
                .andExpect(jsonPath("$.correlationId").value("purchase-anonymous"));

        verifyNoInteractions(registration, approvals);
    }

    @Test
    void anonymousRequestWithoutAHeaderSharesItsGeneratedIdWithSecurity() throws Exception {
        MvcResult result = mvc.perform(get(PATH + "/" + ID.value()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andReturn();

        assertGeneratedIdMatchesTheBody(result);
        verifyNoInteractions(registration, approvals);
    }

    @Test
    void invalidTokenUsesTheSameIdWithoutLeakingDecoderDetails() throws Exception {
        when(jwtDecoder.decode("invalid.token.value"))
                .thenThrow(new BadJwtException("Private signature details"));

        mvc.perform(get(PATH + "/" + ID.value())
                        .header(HEADER, "purchase-invalid-token")
                        .header("Authorization", "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HEADER, "purchase-invalid-token"))
                .andExpect(jsonPath("$.correlationId").value("purchase-invalid-token"))
                .andExpect(jsonPath("$.message").value("valid token required"))
                .andExpect(content().string(not(containsString("Private signature details"))));

        verifyNoInteractions(registration, approvals);
    }

    @Test
    void forbiddenRequestSharesTheIdBetweenSecurityAndResponse() throws Exception {
        mvc.perform(post(PATH + "/" + ID.value() + "/approve").with(requester())
                        .header(HEADER, "purchase-forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(header().string(HEADER, "purchase-forbidden"))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("not allowed for your role"))
                .andExpect(jsonPath("$.correlationId").value("purchase-forbidden"));

        verifyNoInteractions(approvals);
    }

    @Test
    void successfulReadKeepsTheIdInMdcDuringTheServiceAndEchoesIt() throws Exception {
        PurchaseRequest stored = PurchaseRequest.draft(ID, "PR-CORRELATION", "Office monitors");
        when(registration.require(ID)).thenAnswer(invocation -> {
            assertEquals("purchase-read", MDC.get("correlationId"));
            return stored;
        });

        mvc.perform(get(PATH + "/" + ID.value()).with(requester()).header(HEADER, "purchase-read"))
                .andExpect(status().isOk())
                .andExpect(header().string(HEADER, "purchase-read"))
                .andExpect(jsonPath("$.status").value("DRAFT"));

        verify(registration).require(ID);
    }

    @Test
    void unexpectedFailureKeepsOneIdAndClearsMdcAfterTheError() throws Exception {
        when(registration.require(ID)).thenAnswer(invocation -> {
            assertEquals("purchase-error", MDC.get("correlationId"));
            throw new RuntimeException("Private service details");
        });

        mvc.perform(get(PATH + "/" + ID.value()).with(requester()).header(HEADER, "purchase-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string(HEADER, "purchase-error"))
                .andExpect(jsonPath("$.code").value("INTERNAL"))
                .andExpect(jsonPath("$.message").value("unexpected error"))
                .andExpect(jsonPath("$.correlationId").value("purchase-error"))
                .andExpect(content().string(not(containsString("Private service details"))));

        verify(registration).require(ID);
    }

    @Test
    void unavailableBudgetIs503WithTheSameIdAndSafeErrorMessage() throws Exception {
        when(approvals.approve(ID, "timur"))
                .thenThrow(new DownstreamUnavailable("Private downstream connection details"));

        mvc.perform(post(PATH + "/" + ID.value() + "/approve").with(approver())
                        .header(HEADER, "purchase-unavailable"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string(HEADER, "purchase-unavailable"))
                .andExpect(jsonPath("$.code").value("DOWNSTREAM"))
                .andExpect(jsonPath("$.message").value("downstream unavailable"))
                .andExpect(jsonPath("$.correlationId").value("purchase-unavailable"))
                .andExpect(jsonPath("$.*", hasSize(3)));

        verify(approvals).approve(ID, "timur");
    }

    @Test
    void rejectedBudgetIs422WithTheSameIdAndSafeErrorMessage() throws Exception {
        when(approvals.approve(ID, "timur"))
                .thenThrow(new DownstreamRejected("Private downstream rejection details"));

        mvc.perform(post(PATH + "/" + ID.value() + "/approve").with(approver())
                        .header(HEADER, "purchase-rejected"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(header().string(HEADER, "purchase-rejected"))
                .andExpect(jsonPath("$.code").value("DOWNSTREAM_REJECTED"))
                .andExpect(jsonPath("$.message").value("downstream rejected the request"))
                .andExpect(jsonPath("$.correlationId").value("purchase-rejected"))
                .andExpect(jsonPath("$.*", hasSize(3)));

        verify(approvals).approve(ID, "timur");
    }

    private MockHttpServletRequestBuilder invalidCreate() {
        return post(PATH).with(requester()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"businessKey\":\"PR-CORRELATION\",\"title\":\"\"}");
    }

    private String assertGeneratedIdMatchesTheBody(MvcResult result) throws Exception {
        String id = result.getResponse().getHeader(HEADER);
        assertNotNull(id, "Every response must carry a correlation id");
        assertEquals(id, UUID.fromString(id).toString(), "A generated id must be a canonical UUID");
        ApiError error = json.readValue(result.getResponse().getContentAsString(), ApiError.class);
        assertEquals(id, error.correlationId());
        return id;
    }

    private static Stream<String> invalidHeaders() {
        return Stream.of("x".repeat(65), "purchase id", "   ", "");
    }
}
