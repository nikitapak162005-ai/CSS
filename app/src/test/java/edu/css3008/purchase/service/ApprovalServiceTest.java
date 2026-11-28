package edu.css3008.purchase.service;

import edu.css3008.purchase.config.RequestConfiguration;
import edu.css3008.purchase.domain.PurchaseRequest;
import edu.css3008.purchase.domain.RequestId;
import edu.css3008.purchase.domain.RequestNotFound;
import edu.css3008.purchase.domain.RequestStatus;
import edu.css3008.purchase.domain.RequestStore;
import edu.css3008.purchase.domain.TransitionRejected;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * The second lock: @PreAuthorize on the service method, checked with the real rule chain.
 */
@SpringJUnitConfig(ApprovalServiceTest.MethodSecurityOnly.class)
class ApprovalServiceTest {
    @Autowired
    private ApprovalService approvals;
    @Autowired
    private RequestStore store;

    @BeforeEach
    void resetStore() {
        reset(store);
    }

    @Test
    @WithMockUser(username = "aliya", roles = "REQUESTER")
    void requesterIsRefusedBeforeTheStoreIsTouched() {
        assertThrows(AccessDeniedException.class, () -> approvals.approve(RequestId.newId(), "aliya"));
        verifyNoInteractions(store);
    }

    @Test
    void anonymousCallerIsRefused() {
        assertThrows(AuthenticationCredentialsNotFoundException.class,
                () -> approvals.approve(RequestId.newId(), "nobody"));
        verifyNoInteractions(store);
    }

    @Test
    @WithMockUser(username = "timur", roles = "APPROVER")
    void approverMovesDraftToApproved() {
        PurchaseRequest draft = PurchaseRequest.draft(RequestId.newId(), "PR-19", "Monitors");
        when(store.findById(draft.id())).thenReturn(Optional.of(draft));

        PurchaseRequest approved = approvals.approve(draft.id(), "timur");

        assertEquals(RequestStatus.APPROVED, approved.status());
        assertEquals(draft.id(), approved.id());
        verify(store).updateStatus(draft.id(), RequestStatus.APPROVED);
    }

    @Test
    @WithMockUser(username = "timur", roles = "APPROVER")
    void policyRefusesASecondApprovalAndNothingIsStored() {
        PurchaseRequest approved = PurchaseRequest.draft(RequestId.newId(), "PR-19", "Monitors")
                .withStatus(RequestStatus.APPROVED);
        when(store.findById(approved.id())).thenReturn(Optional.of(approved));

        assertThrows(TransitionRejected.class, () -> approvals.approve(approved.id(), "timur"));
        verify(store, never()).updateStatus(any(), any());
    }

    @Test
    @WithMockUser(username = "timur", roles = "APPROVER")
    void unknownIdIsNotFound() {
        RequestId id = RequestId.newId();
        when(store.findById(id)).thenReturn(Optional.empty());

        assertThrows(RequestNotFound.class, () -> approvals.approve(id, "timur"));
        verify(store, never()).updateStatus(any(), any());
    }

    @Configuration
    @EnableMethodSecurity
    @Import({RequestConfiguration.class, RequestService.class, ApprovalService.class})
    static class MethodSecurityOnly {
        @Bean
        RequestStore store() {
            return mock(RequestStore.class);
        }
    }
}
