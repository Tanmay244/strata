package com.strata.store;

import com.strata.PostgresTestDatabase;
import org.junit.jupiter.api.condition.EnabledIf;

/**
 * Runs the shared {@link StrataStoreContract} against {@link JdbcStrataStore} on a real Postgres
 * database migrated by Flyway. Integrates with: Postgres 16, the V1 schema, the Postgres JDBC
 * driver and Spring {@code JdbcClient}.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
@EnabledIf("com.strata.PostgresTestDatabase#isAvailable")
class PostgresStoreContractTest extends StrataStoreContract {

  @Override
  protected StrataStore emptyStore() {
    return PostgresTestDatabase.emptyStore();
  }
}
