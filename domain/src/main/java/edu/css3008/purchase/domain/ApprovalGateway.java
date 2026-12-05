package edu.css3008.purchase.domain;

@FunctionalInterface
public interface ApprovalGateway {
    void requestApproval(RequestId id);
}
