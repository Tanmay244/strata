package com.strata.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link Timestamps}. Partitions: docs/partitions/units/Models.md.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
class TimestampsTest {

  @RepeatedTest(20)
  @DisplayName("T1 | Timestamps carry no sub-microsecond digits, so Postgres keeps them exactly")
  void truncatesToMicroseconds() {
    assertEquals(0, Timestamps.now().getNano() % 1_000);
  }

  @Test
  @DisplayName("T2 | A timestamp is never later than the clock reading after it")
  void isNotInTheFuture() {
    Instant stamp = Timestamps.now();

    assertFalse(stamp.isAfter(Instant.now()));
  }
}
