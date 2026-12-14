package edu.css3008.purchase.service;

import edu.css3008.purchase.domain.PurchaseRequest;
import edu.css3008.purchase.domain.ApprovalGateway;
import edu.css3008.purchase.domain.DownstreamUnavailable;
import edu.css3008.purchase.domain.DownstreamRejected;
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
    private final ApprovalGateway budget;

    public ApprovalService(RequestStore store, RequestService requests, ApprovalGateway budget) {
        this.store = store;
        this.requests = requests;
        this.budget = budget;
    }

    @PreAuthorize("hasRole('APPROVER')")
    @Transactional
    public PurchaseRequest approve(RequestId id, String approver) {
        Objects.requireNonNull(id, "Request ID must not be null");
        Objects.requireNonNull(approver, "Approver must not be null");
        PurchaseRequest current = store.findById(id).orElseThrow(() -> new RequestNotFound(id));
        if (current.status().equals(RequestStatus.APPROVED)) {
            return current;
        }
        // No procurement hold is stored yet. The hold only blocks ordering, never approval.
        RequestStatus next = requests.move(current.status(), RequestStatus.APPROVED, false);
        try {
            budget.requestApproval(id);
        } catch (DownstreamUnavailable failure) {
            log.info("Budget check unavailable requestId={}", id.value());
            throw failure;
        } catch (DownstreamRejected failure) {
            log.info("Budget check rejected requestId={}", id.value());
            throw failure;
        }
        store.updateStatus(id, next);
        log.info("Purchase request {} approved by {}", id.value(), approver);
        return current.withStatus(next);
    }
}
