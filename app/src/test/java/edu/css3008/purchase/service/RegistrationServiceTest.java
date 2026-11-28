package edu.css3008.purchase.service;

import edu.css3008.purchase.domain.PurchaseRequest;
import edu.css3008.purchase.domain.RequestId;
import edu.css3008.purchase.domain.RequestNotFound;
import edu.css3008.purchase.domain.RequestStatus;
import edu.css3008.purchase.domain.RequestStore;
import edu.css3008.purchase.dto.RegisterRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {
    private final RequestStore store = mock(RequestStore.class);
    private final RegistrationService service = new RegistrationService(store);

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {" ", "   "})
    void rejectsBlankLookupKeysBeforeCallingPersistence(String businessKey) {
        assertThrows(IllegalArgumentException.class, () -> service.countByBusinessKey(businessKey));
        verifyNoInteractions(store);
    }

    @Test
    void rejectsNullLookupKeysBeforeCallingPersistence() {
        assertThrows(NullPointerException.class, () -> service.countByBusinessKey(null));
        verifyNoInteractions(store);
    }

    @Test
    void requireReturnsTheStoredRequest() {
        PurchaseRequest stored = PurchaseRequest.draft(RequestId.newId(), "PR-19", "Office chairs");
        when(store.findById(stored.id())).thenReturn(Optional.of(stored));
        assertSame(stored, service.require(stored.id()));
    }

    @Test
    void requireThrowsNotFoundForAnUnknownId() {
        RequestId id = RequestId.newId();
        when(store.findById(id)).thenReturn(Optional.empty());
        RequestNotFound failure = assertThrows(RequestNotFound.class, () -> service.require(id));
        assertTrue(failure.getMessage().contains(id.value().toString()));
    }

    @Test
    void registerReturnsTheInsertedDraft() {
        RequestId id = RequestId.newId();
        PurchaseRequest created = service.register(new RegisterRequest(id, " PR-19 ", "Office chairs"));
        assertEquals(id, created.id());
        assertEquals("PR-19", created.businessKey());
        assertEquals(RequestStatus.DRAFT, created.status());
        verify(store).insert(created);
    }

    @Test
    void normalizesLookupKeysInTheSameWayAsRegistration() {
        when(store.countByBusinessKey("PR-19")).thenReturn(1L);
        assertEquals(1, service.countByBusinessKey(" PR-19 "));
        verify(store).countByBusinessKey("PR-19");
        verifyNoMoreInteractions(store);
    }
}
