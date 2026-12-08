package com.strata.common;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * The single place that turns exceptions into HTTP error responses. Every error the API returns
 * has the same body, {@code {"error": "<message>"}}: our own exceptions, the
 * {@link ResponseStatusException}s thrown by the services, and the errors Spring raises before a
 * controller runs (malformed JSON, wrong method or media type, unknown path). A 401 from the token
 * filter uses the same body. See docs/partitions/api/error-responses.md.
 *
 * <p>W3 unified error responses (L7, #39) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  /** Endpoints that are still stubs answer 501 Not Implemented. */
  @ExceptionHandler(UnsupportedOperationException.class)
  public ResponseEntity<Map<String, String>> handleNotImplemented(
      UnsupportedOperationException ex) {
    return error(HttpStatus.NOT_IMPLEMENTED, ex.getMessage());
  }

  /** Missing or invalid request fields answer 400 Bad Request. */
  @ExceptionHandler(InvalidRequestException.class)
  public ResponseEntity<Map<String, String>> handleInvalidRequest(InvalidRequestException ex) {
    return error(HttpStatus.BAD_REQUEST, ex.getMessage());
  }

  /** Unknown resources answer 404 Not Found. */
  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<Map<String, String>> handleNotFound(ResourceNotFoundException ex) {
    return error(HttpStatus.NOT_FOUND, ex.getMessage());
  }

  /** State conflicts, such as an already finalized analysis, answer 409 Conflict. */
  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<Map<String, String>> handleConflict(ConflictException ex) {
    return error(HttpStatus.CONFLICT, ex.getMessage());
  }

  /** Requests that cannot be processed, such as a bad consensus, answer 422. */
  @ExceptionHandler(UnprocessableException.class)
  public ResponseEntity<Map<String, String>> handleUnprocessable(UnprocessableException ex) {
    return error(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
  }

  /** Anything unexpected answers 500 without leaking internals; the cause is logged. */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String, String>> handleUnexpected(Exception ex) {
    LOG.error("Unexpected error", ex);
    return error(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
  }

  /**
   * Gives the errors Spring raises itself, and the {@link ResponseStatusException}s thrown by the
   * services, the same body as everything else, keeping any headers such as {@code Allow}.
   */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      @Nullable Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    Object resolved = body;
    if (resolved == null && ex instanceof ErrorResponse errorResponse) {
      // Fills in the reason a ResponseStatusException was thrown with, which the body lacks.
      resolved =
          errorResponse.updateAndGetBody(getMessageSource(), LocaleContextHolder.getLocale());
    }
    String message = resolved instanceof ProblemDetail problem ? problem.getDetail() : null;
    HttpHeaders json = new HttpHeaders();
    json.putAll(headers);
    json.setContentType(MediaType.APPLICATION_JSON);
    return new ResponseEntity<>(
        Map.of("error", messageOrReason(message, statusCode)), json, statusCode);
  }

  private static ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
    // An explicit JSON content type keeps the error readable whatever Accept header the client
    // sent; without it, Accept: text/plain made the response itself fail with an empty 500.
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_JSON)
        .body(Map.of("error", messageOrReason(message, status)));
  }

  /** Never returns null or blank: falls back to the standard reason phrase of the status. */
  private static String messageOrReason(@Nullable String message, HttpStatusCode status) {
    if (message != null && !message.isBlank()) {
      return message;
    }
    HttpStatus known = HttpStatus.resolve(status.value());
    return known == null ? "Error " + status.value() : known.getReasonPhrase();
  }
}
