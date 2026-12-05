package edu.css3008.purchase.domain;

public final class DownstreamRejected extends RuntimeException {
    public DownstreamRejected(String message) {
        super(message);
    }

    public DownstreamRejected(String message, Throwable cause) {
        super(message, cause);
    }
}
