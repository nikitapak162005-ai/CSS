package edu.css3008.purchase.domain;

public final class RequestNotFound extends RuntimeException {
    public RequestNotFound(RequestId id) {
        super("purchase request not found: " + id.value());
    }
}
