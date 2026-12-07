package com.strata.common;

/**
 * Thrown inside a store transaction when another request with the same requestId claimed the
 * idempotency receipt first. Throwing it rolls the transaction back; the service then catches it
 * and answers from the winner's receipt. It never reaches a client.
 *
 * <p>AI-assisted (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
public class ReceiptTakenException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception for {@code requestId}. */
  public ReceiptTakenException(String requestId) {
    super("requestId " + requestId + " was claimed by a concurrent request");
  }
}
