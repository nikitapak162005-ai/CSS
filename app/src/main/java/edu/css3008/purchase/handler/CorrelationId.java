package edu.css3008.purchase.handler;

import jakarta.servlet.http.HttpServletRequest;

import java.util.UUID;

/**
 * Reads X-Correlation-Id from the caller, or mints a new id when the header is missing or blank.
 */
final class CorrelationId {
    static final String HEADER = "X-Correlation-Id";

    private CorrelationId() {}

    static String from(HttpServletRequest request) {
        String id = request.getHeader(HEADER);
        if (id == null || id.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return id;
    }
}
