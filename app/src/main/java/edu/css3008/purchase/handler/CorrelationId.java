package edu.css3008.purchase.handler;

import org.slf4j.MDC;

/**
 * Reads the id already chosen by CorrelationFilter. Error handlers never create another id.
 */
final class CorrelationId {
    static final String HEADER = "X-Correlation-Id";

    private CorrelationId() {}

    static String current() {
        String id = MDC.get("correlationId");
        return id == null || id.isBlank() ? "missing" : id;
    }
}
