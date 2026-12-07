package com.strata.store;

import com.strata.PostgresTestDatabase;
import org.junit.jupiter.api.condition.EnabledIf;

/**
 * Runs the shared {@link ClientStoreContract} against {@link JdbcClientStore} on a real Postgres
 * database. Integrates with: Postgres 16 and the {@code clients} table from the V1 schema.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
@EnabledIf("com.strata.PostgresTestDatabase#isAvailable")
class PostgresClientStoreContractTest extends ClientStoreContract {

  @Override
  protected ClientStore emptyStore() {
    return PostgresTestDatabase.emptyClientStore();
  }
}
