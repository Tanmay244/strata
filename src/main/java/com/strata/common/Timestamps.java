package com.strata.common;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Creates record timestamps at the precision every store keeps.
 *
 * <p>Postgres {@code timestamptz} stores microseconds. Truncating here means a record read back
 * from the database carries exactly the timestamp the client saw in the first response, so a
 * replayed request returns the same receipt.
 *
 * <p>AI-assisted (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
public final class Timestamps {

  private Timestamps() {}

  /** Returns the current time truncated to microseconds. */
  public static Instant now() {
    return Instant.now().truncatedTo(ChronoUnit.MICROS);
  }
}
