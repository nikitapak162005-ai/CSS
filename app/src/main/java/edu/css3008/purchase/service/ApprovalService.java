package edu.css3008.purchase.service;

import edu.css3008.purchase.domain.PurchaseRequest;
import edu.css3008.purchase.domain.RequestId;
import edu.css3008.purchase.domain.RequestNotFound;
import edu.css3008.purchase.domain.RequestStatus;
import edu.css3008.purchase.domain.RequestStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * The locked action: only an APPROVER may move a purchase request from DRAFT to APPROVED.
 */
@Service
public class ApprovalService {
    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);

    private final RequestStore store;
    private final RequestService requests;

    public ApprovalService(RequestStore store, RequestService requests) {
        this.store = store;
        this.requests = requests;
    }

    @PreAuthorize("hasRole('APPROVER')")
    @Transactional
    public PurchaseRequest approve(RequestId id, String approver) {
        Objects.requireNonNull(id, "Request ID must not be null");
        Objects.requireNonNull(approver, "Approver must not be null");
        PurchaseRequest current = store.findById(id).orElseThrow(() -> new RequestNotFound(id));
        // No procurement hold is stored yet. The hold only blocks ordering, never approval.
        RequestStatus next = requests.move(current.status(), RequestStatus.APPROVED, false);
        store.updateStatus(id, next);
        log.info("Purchase request {} approved by {}", id.value(), approver);
        return current.withStatus(next);
    }
}
