package com.strata.service;

import com.strata.PostgresTestDatabase;
import com.strata.store.StrataStore;
import org.junit.jupiter.api.condition.EnabledIf;

/**
 * Runs {@link AtomicTransitionsContract} on the Postgres store, where the guarantees come from
 * {@code SELECT ... FOR UPDATE} row locks, transactions and the receipt primary key rather than
 * a Java lock. Integrates with: Postgres 16 under concurrent connections.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
@EnabledIf("com.strata.PostgresTestDatabase#isAvailable")
class PostgresAtomicTransitionsTest extends AtomicTransitionsContract {

  @Override
  protected StrataStore emptyStore() {
    return PostgresTestDatabase.emptyStore();
  }
}
