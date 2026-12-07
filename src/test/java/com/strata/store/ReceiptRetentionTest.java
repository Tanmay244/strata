package com.strata.store;

import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link ReceiptRetention}: receipts inside the retention period are kept and
 * older ones are deleted.
 *
 * <p>Partitions: docs/partitions/units/IdempotencyReceipts.md.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
class ReceiptRetentionTest {

  private static final Duration RETENTION = Duration.ofDays(30);

  @Test
  @DisplayName("IR7 | A receipt inside the retention period is kept")
  void keepsReceiptsInsideTheRetentionPeriod() {
    InMemoryStore store = storeWithReceipt();

    int deleted = jobAt(store, Instant.now().plus(Duration.ofDays(29))).purgeExpiredReceipts();

    assertEquals(0, deleted);
    assertTrue(store.findReceipt(OWNER, "create-analysis", "req-1").isPresent());
  }

  @Test
  @DisplayName("IR8 | A receipt past the retention period is deleted")
  void deletesReceiptsOlderThanTheRetentionPeriod() {
    InMemoryStore store = storeWithReceipt();

    int deleted = jobAt(store, Instant.now().plus(Duration.ofDays(31))).purgeExpiredReceipts();

    assertEquals(1, deleted);
    assertTrue(store.findReceipt(OWNER, "create-analysis", "req-1").isEmpty());
  }

  @Test
  @DisplayName("IR7 | The production job keeps a receipt written just now")
  void productionConstructorUsesTheSystemClock() {
    InMemoryStore store = storeWithReceipt();

    assertEquals(0, new ReceiptRetention(store, RETENTION).purgeExpiredReceipts());
  }

  private static InMemoryStore storeWithReceipt() {
    InMemoryStore store = new InMemoryStore();
    store.saveReceipt(OWNER, "create-analysis", "req-1", "ana-1");
    return store;
  }

  private static ReceiptRetention jobAt(StrataStore store, Instant now) {
    return new ReceiptRetention(store, RETENTION, Clock.fixed(now, ZoneOffset.UTC));
  }
}
