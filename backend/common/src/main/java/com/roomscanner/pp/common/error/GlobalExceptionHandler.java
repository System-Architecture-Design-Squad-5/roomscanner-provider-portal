package com.roomscanner.pp.common.error;

import com.roomscanner.pp.common.tracing.TraceContext;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Turns exceptions from PP REST controllers into the standard error body. Registered automatically in
 * servlet services; switch off with {@code pp.web.error-handler.enabled=false}.
 *
 * <p>{@code requestId} is the current trace ID, so a user-reported error can be found in the logs.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorBody> handleApi(ApiException e) {
        return respond(e.toApiError(requestId(), now()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorBody> handleInvalidBody(MethodArgumentNotValidException e) {
        List<ErrorDetail> details = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new ErrorDetail(f.getField(), f.getDefaultMessage()))
                .toList();
        return respond(CommonErrorCode.VALIDATION_ERROR, "Request validation failed.", details);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorBody> handleConstraint(ConstraintViolationException e) {
        List<ErrorDetail> details = e.getConstraintViolations().stream()
                .map(v -> new ErrorDetail(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return respond(CommonErrorCode.VALIDATION_ERROR, "Request validation failed.", details);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
        MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorBody> handleUnreadable(Exception e) {
        return respond(CommonErrorCode.VALIDATION_ERROR, "Malformed request.", List.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorBody> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        ApiError error = ApiError.of(CommonErrorCode.METHOD_NOT_ALLOWED, "Method not allowed.", List.of(), requestId(), now());
        return ResponseEntity.status(error.getHttpStatus()).headers(e.getHeaders()).body(new ErrorBody(error));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorBody> handleUnsupportedMedia(HttpMediaTypeNotSupportedException e) {
        return respond(CommonErrorCode.UNSUPPORTED_MEDIA_TYPE, "Unsupported request content type.", List.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorBody> handleNotFound(NoResourceFoundException e) {
        return respond(CommonErrorCode.RESOURCE_NOT_FOUND, "Resource not found.", List.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorBody> handleUnexpected(Exception e) {
        log.error("Unhandled exception", e);
        return respond(CommonErrorCode.INTERNAL_ERROR, "Something went wrong. Please try again later.", List.of());
    }

    private ResponseEntity<ErrorBody> respond(ErrorCode code, String message, List<ErrorDetail> details) {
        return respond(ApiError.of(code, message, details, requestId(), now()));
    }

    private static ResponseEntity<ErrorBody> respond(ApiError error) {
        var response = ResponseEntity.status(error.getHttpStatus());
        if (error.getHttpStatus() == 429 && error.getExtensions().get("retryAfterSeconds") instanceof Integer seconds) {
            response.header(HttpHeaders.RETRY_AFTER, seconds.toString());
        }
        return response.body(new ErrorBody(error));
    }

    private static String requestId() {
        UUID trace = TraceContext.current();
        return trace == null ? null : trace.toString();
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
