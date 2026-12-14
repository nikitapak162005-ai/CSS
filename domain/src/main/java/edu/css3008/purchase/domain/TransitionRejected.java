package edu.css3008.purchase.domain;

/**
 * A business rule forbids this status change. It is still an IllegalStateException.
 */
public final class TransitionRejected extends IllegalStateException {
    public TransitionRejected(String message) {
        super(message);
    }
}
