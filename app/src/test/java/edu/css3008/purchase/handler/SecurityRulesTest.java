package edu.css3008.purchase.handler;

import edu.css3008.purchase.domain.PurchaseRequest;
import edu.css3008.purchase.domain.RequestId;
import edu.css3008.purchase.domain.RequestStatus;
import edu.css3008.purchase.domain.TransitionRejected;
import edu.css3008.purchase.service.ApprovalService;
import edu.css3008.purchase.service.RegistrationService;
import edu.css3008.purchase.service.TokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.autoconfigure.endpoint.EndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.health.HealthEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.web.server.ManagementContextAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.web.servlet.ServletManagementContextAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static edu.css3008.purchase.handler.WebSlice.approver;
import static edu.css3008.purchase.handler.WebSlice.requester;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Locks the README rules table: 401 without a token, 403 for the wrong role, success for the right one.
 */
@WebMvcTest({PurchaseRequestController.class, AuthController.class})
@ImportAutoConfiguration({EndpointAutoConfiguration.class, WebEndpointAutoConfiguration.class,
        HealthEndpointAutoConfiguration.class, ManagementContextAutoConfiguration.class,
        ServletManagementContextAutoConfiguration.class})
class SecurityRulesTest {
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
    void readWithoutTokenIs401AndTheServiceDoesNotRun() throws Exception {
        mvc.perform(get(PATH + "/" + RequestId.newId().value()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("valid token required"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.*", hasSize(3)));
        verifyNoInteractions(registration);
    }

    @Test
    void badTokenIs401() throws Exception {
        when(jwtDecoder.decode(anyString())).thenThrow(new BadJwtException("signature does not match"));

        mvc.perform(get(PATH + "/" + RequestId.newId().value()).header("Authorization", "Bearer not.a.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(content().string(not(containsString("signature"))));
        verifyNoInteractions(registration);
    }

    @Test
    void requesterOnTheLockedVerbIs403AndTheServiceDoesNotRun() throws Exception {
        mvc.perform(post(PATH + "/" + RequestId.newId().value() + "/approve").with(requester())
                        .header("X-Correlation-Id", "lab5-check-403"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("not allowed for your role"))
                .andExpect(jsonPath("$.correlationId").value("lab5-check-403"));
        verifyNoInteractions(approvals);
    }

    @Test
    void lockedVerbWithoutTokenIs401() throws Exception {
        mvc.perform(post(PATH + "/" + RequestId.newId().value() + "/approve"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(approvals);
    }

    @Test
    void approverOnTheLockedVerbSucceedsAndTheActorComesFromTheToken() throws Exception {
        PurchaseRequest approved = PurchaseRequest.draft(RequestId.newId(), "PR-19", "Monitors")
                .withStatus(RequestStatus.APPROVED);
        when(approvals.approve(approved.id(), "timur")).thenReturn(approved);

        mvc.perform(post(PATH + "/" + approved.id().value() + "/approve").with(approver())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actor\":\"someone-else\",\"role\":\"APPROVER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        verify(approvals).approve(approved.id(), "timur");
    }

    @Test
    void policyRefusalIs409() throws Exception {
        RequestId id = RequestId.newId();
        when(approvals.approve(id, "timur"))
                .thenThrow(new TransitionRejected("Cannot move a purchase request from APPROVED to APPROVED"));

        mvc.perform(post(PATH + "/" + id.value() + "/approve").with(approver()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
    }

    @Test
    void requesterCanStillCreateAndRead() throws Exception {
        PurchaseRequest stored = PurchaseRequest.draft(RequestId.newId(), "PR-19", "Monitors");
        when(registration.require(stored.id())).thenReturn(stored);

        mvc.perform(get(PATH + "/" + stored.id().value()).with(requester()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void healthIsOpenWithoutToken() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void meReturnsTheUserFromTheToken() throws Exception {
        mvc.perform(get("/api/me").with(requester()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("aliya"))
                .andExpect(jsonPath("$.authorities[0]").value("ROLE_REQUESTER"));
        mvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unlistedPathsAreDenied() throws Exception {
        mvc.perform(get("/api/v2/anything").with(approver())).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/env").with(approver()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/internal").with(approver())).andExpect(status().isForbidden());
    }

    @Test
    void loginReturnsABearerTokenFor15Minutes() throws Exception {
        var user = UsernamePasswordAuthenticationToken.authenticated("aliya", null,
                List.of(new SimpleGrantedAuthority("ROLE_REQUESTER")));
        when(authentication.authenticate(any())).thenReturn(user);
        when(tokens.issue(user)).thenReturn("signed.token.value");
        when(tokens.lifetimeSeconds()).thenReturn(900L);

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"aliya\",\"password\":\"requester-dev\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("signed.token.value"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(content().string(not(containsString("requester-dev"))));
    }

    @Test
    void badLoginIs401WithOneMessage() throws Exception {
        when(authentication.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("bad username or password"));
        verifyNoInteractions(tokens);
    }

    @Test
    void blankLoginIs400() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"aliya\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.message").value("password must not be blank"));
        verifyNoInteractions(authentication);
    }
}
