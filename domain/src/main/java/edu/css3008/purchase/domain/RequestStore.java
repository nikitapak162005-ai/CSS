package edu.css3008.purchase.domain;

import java.util.Optional;

public interface RequestStore {
    void insert(PurchaseRequest request);

    long countByBusinessKey(String businessKey);

    Optional<PurchaseRequest> findById(RequestId id);

    void updateStatus(RequestId id, RequestStatus status);
}
