package edu.css3008.purchase.domain;

public final class DownstreamUnavailable extends RuntimeException {
    public DownstreamUnavailable(String message) {
        super(message);
    }

    public DownstreamUnavailable(String message, Throwable cause) {
        super(message, cause);
    }
}
