package com.strata.controller;

import com.strata.auth.TokenAuthFilter;
import com.strata.dto.DetectConflictsResponse;
import com.strata.service.ConflictService;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * HTTP endpoint for Detect Conflicts.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
@RestController
@RequestMapping("/analyses")
public class ConflictController {

  private final ConflictService service;

  public ConflictController(ConflictService service) {
    this.service = service;
  }

  /** Returns conflicts at the requested threshold, or 0.6 when it is omitted. */
  @GetMapping("/{analysisId}/conflicts")
  public ResponseEntity<DetectConflictsResponse> detectConflicts(
      @RequestAttribute(TokenAuthFilter.CLIENT_ID_ATTRIBUTE) String clientId,
      @PathVariable String analysisId,
      @RequestParam(required = false) String conflictThreshold) {
    // Bind as text to distinguish an omitted parameter (default) from an empty value (400).
    // Spring's Double binding would otherwise turn an empty query value into null.
    Double threshold = conflictThreshold == null ? null : parseThreshold(conflictThreshold);
    return ResponseEntity.ok(service.detectConflicts(clientId, analysisId, threshold));
  }

  private static double parseThreshold(String value) {
    if (isPlainDecimal(value)) {
      // Check the exact bounds before converting to double, which can round to 0 or 1.
      BigDecimal threshold = new BigDecimal(value);
      if (threshold.signum() >= 0 && threshold.compareTo(BigDecimal.ONE) <= 0) {
        return threshold.doubleValue();
      }
    }
    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
        "conflictThreshold must be a finite number in [0, 1]");
  }

  // AI-assisted decimal validation for L10.
  private static boolean isPlainDecimal(String value) {
    int start = value.startsWith("+") || value.startsWith("-") ? 1 : 0;
    boolean decimalPointSeen = false;
    boolean lastWasDigit = false;
    for (int index = start; index < value.length(); index++) {
      char character = value.charAt(index);
      lastWasDigit = character >= '0' && character <= '9';
      if (!lastWasDigit) {
        if (character != '.' || decimalPointSeen) {
          return false;
        }
        decimalPointSeen = true;
      }
    }
    return lastWasDigit;
  }

  /** Returns a structured error for M4 without changing other milestones' error handling. */
  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ProblemDetail> handleConflictError(ResponseStatusException ex) {
    return ResponseEntity.status(ex.getStatusCode())
        .body(ProblemDetail.forStatusAndDetail(ex.getStatusCode(), ex.getReason()));
  }
}
