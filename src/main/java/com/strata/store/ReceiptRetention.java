package com.strata.store;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes idempotency receipts older than the retention period, so receipts do not grow without
 * bound (L11).
 *
 * <p>A retry is answered from its receipt only within the retention period
 * ({@code strata.idempotency.receipt-retention}, 30 days by default). After that the same
 * requestId is treated as new. The purge runs every {@code strata.idempotency.purge-interval}
 * (one hour by default).
 *
 * <p>AI-assisted (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
@Component
public class ReceiptRetention {

  private final StrataStore store;
  private final Duration retention;
  private final Clock clock;

  /** Creates the job for {@code store}, keeping receipts for {@code retention}. */
  @Autowired
  public ReceiptRetention(
      StrataStore store,
      @Value("${strata.idempotency.receipt-retention:P30D}") Duration retention) {
    this(store, retention, Clock.systemUTC());
  }

  ReceiptRetention(StrataStore store, Duration retention, Clock clock) {
    this.store = store;
    this.retention = retention;
    this.clock = clock;
  }

  /** Deletes expired receipts and returns how many were deleted. */
  @Scheduled(
      initialDelayString = "${strata.idempotency.purge-interval:PT1H}",
      fixedDelayString = "${strata.idempotency.purge-interval:PT1H}")
  public int purgeExpiredReceipts() {
    Instant cutoff = clock.instant().minus(retention);
    return store.purgeReceiptsBefore(cutoff);
  }
}
