package com.strata.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class IdempotencyHelperTest {

  @Test
  void sameRequestIdCreatesOnlyOnce() {
    IdempotencyHelper<String> helper = new IdempotencyHelper<>();
    AtomicInteger calls = new AtomicInteger();

    String first = helper.getOrCreate("req-1", () -> "record-" + calls.incrementAndGet());
    String second = helper.getOrCreate("req-1", () -> "record-" + calls.incrementAndGet());

    assertEquals("record-1", first);
    assertEquals(first, second);
    assertEquals(1, calls.get());
  }

  @Test
  void differentRequestIdsCreateSeparateRecords() {
    IdempotencyHelper<String> helper = new IdempotencyHelper<>();

    assertEquals("a", helper.getOrCreate("req-1", () -> "a"));
    assertEquals("b", helper.getOrCreate("req-2", () -> "b"));
  }

  @Test
  void findReturnsEmptyForUnknownRequestId() {
    IdempotencyHelper<String> helper = new IdempotencyHelper<>();

    assertTrue(helper.find("missing").isEmpty());
  }

  // AI-generated (Codex)
  @Test
  @DisplayName("I1 | A failed creation leaves its key available for retry")
  void failedCreationLeavesKeyAvailableForRetry() {
    IdempotencyHelper<String> helper = new IdempotencyHelper<>();

    assertThrows(IllegalStateException.class, () -> helper.getOrCreate("req-1", () -> {
      throw new IllegalStateException("Creation failed");
    }));
    assertTrue(helper.find("req-1").isEmpty());
    assertEquals("record-1", helper.getOrCreate("req-1", () -> "record-1"));
    assertEquals("record-1", helper.find("req-1").orElseThrow());
    assertEquals("record-1", helper.getOrCreate("req-1", () -> "different-record"));
  }

  // AI-generated (Codex)
  @Test
  @DisplayName("I2 | Clearing remembered requests allows keys to be reused")
  void clearAllowsKeysToBeReused() {
    IdempotencyHelper<String> helper = new IdempotencyHelper<>();
    helper.getOrCreate("req-1", () -> "record-1");
    helper.getOrCreate("req-2", () -> "record-2");

    helper.clear();

    assertTrue(helper.find("req-1").isEmpty());
    assertTrue(helper.find("req-2").isEmpty());
    assertEquals("new-record", helper.getOrCreate("req-1", () -> "new-record"));
    assertEquals("new-record", helper.find("req-1").orElseThrow());
  }
}
