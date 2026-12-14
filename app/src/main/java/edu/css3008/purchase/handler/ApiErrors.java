package edu.css3008.purchase.handler;

import edu.css3008.purchase.domain.DuplicateRequest;
import edu.css3008.purchase.domain.DownstreamUnavailable;
import edu.css3008.purchase.domain.DownstreamRejected;
import edu.css3008.purchase.domain.RequestNotFound;
import edu.css3008.purchase.domain.TransitionRejected;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Comparator;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Turns every failure into the error record. Only this class knows HTTP failure statuses.
 */
@RestControllerAdvice
public class ApiErrors {
    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException failure, HttpServletRequest request) {
        String message = failure.getBindingResult().getFieldErrors().stream()
                .sorted(Comparator.comparing(FieldError::getField))
                .map(error -> fieldLabel(error.getField()) + " " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return error(HttpStatus.BAD_REQUEST, "VALIDATION", message, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> invalidPathValue(MethodArgumentTypeMismatchException failure,
                                              HttpServletRequest request) {
        String message = UUID.class.equals(failure.getRequiredType())
                ? failure.getName() + " must be a UUID"
                : failure.getName() + " has an invalid value";
        return error(HttpStatus.BAD_REQUEST, "VALIDATION", message, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadableBody(HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION", "body must be JSON", request);
    }

    @ExceptionHandler(RequestNotFound.class)
    ResponseEntity<ApiError> missing(RequestNotFound failure, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", failure.getMessage(), request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiError> unknownPath(HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "resource not found", request);
    }

    @ExceptionHandler(DuplicateRequest.class)
    ResponseEntity<ApiError> duplicate(DuplicateRequest failure, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DUPLICATE", failure.getMessage(), request);
    }

    @ExceptionHandler(TransitionRejected.class)
    ResponseEntity<ApiError> rejectedTransition(TransitionRejected failure, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "INVALID_TRANSITION", failure.getMessage(), request);
    }

    @ExceptionHandler(DownstreamUnavailable.class)
    ResponseEntity<ApiError> downstreamUnavailable(HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "DOWNSTREAM", "downstream unavailable", request);
    }

    @ExceptionHandler(DownstreamRejected.class)
    ResponseEntity<ApiError> downstreamRejected(HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "DOWNSTREAM_REJECTED",
                "downstream rejected the request", request);
    }

    /** Wrong username and wrong password get the same answer, so no one learns which names exist. */
    @ExceptionHandler(BadCredentialsException.class)
    ResponseEntity<ApiError> badLogin(HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "bad username or password", request);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> unauthenticated(HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "valid token required", request);
    }

    /** The second lock: @PreAuthorize on the service method. */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> forbidden(HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "not allowed for your role", request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError> unsupportedMethod(HttpServletRequest request) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "method not allowed", request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiError> unsupportedMediaType(HttpServletRequest request) {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED",
                "content type must be application/json", request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception failure, HttpServletRequest request) {
        String correlationId = CorrelationId.current();
        log.error("Unexpected error, correlationId={}", correlationId, failure);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiError("INTERNAL", "unexpected error", correlationId));
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String code, String message,
                                           HttpServletRequest request) {
        return ResponseEntity.status(status).body(new ApiError(code, message, CorrelationId.current()));
    }

    /** Turns a JSON field name such as businessKey into the words "business key". */
    private static String fieldLabel(String field) {
        return field.replaceAll("([A-Z])", " $1").toLowerCase(Locale.ROOT);
    }
}
