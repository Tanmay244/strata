# External-integration tests (W2, issue #32)

These tests run the persistence layer against a real Postgres 16 database instead of the
in-memory store. They use the production Flyway migrations, the Postgres JDBC driver and Spring's
`JdbcClient`, so they catch what a test double cannot: SQL errors, schema constraints, JSON and
timestamp round-trips, transactions and row locks.

AI-assisted (Claude Code); see `docs/ai-usage/tushar-mittal.md`.

## Where the database comes from

`src/test/java/com/strata/PostgresTestDatabase.java` picks one, in this order:

1. **A database you already run.** Set `STRATA_TEST_POSTGRES_URL`, `STRATA_TEST_POSTGRES_USER`
   and `STRATA_TEST_POSTGRES_PASSWORD` (or the `strata.test.postgres.url|user|password` system
   properties). The tests empty its tables before each test, so use a throwaway database.
2. **A Testcontainers container** (`postgres:16-alpine`), started once per test run. This is
   what CI uses; it needs Docker.

With neither, the tests are **skipped, not failed**, so `mvn clean verify` still passes on a
machine without Docker. In that case the Postgres tests show as skipped in the Surefire report.

```bash
mvn clean verify                                   # Docker available: Testcontainers
STRATA_TEST_POSTGRES_URL=jdbc:postgresql://localhost:5432/strata_test \
STRATA_TEST_POSTGRES_USER=strata STRATA_TEST_POSTGRES_PASSWORD=... \
  mvn clean verify                                 # your own throwaway database
```

In CI the `test` job runs `mvn verify` on `ubuntu-latest`, which has Docker, so the containers
start there with no extra configuration.

## What each test integrates with

| Test class | Integrates with | What it checks |
|---|---|---|
| `store.PostgresStoreContractTest` | Postgres 16, V1 schema, JDBC driver, `JdbcClient`, Jackson for JSON columns | The same 20 contract tests as the in-memory store (`StrataStoreContract`): every record type round-trips every field (including JSON metadata, null description, null threshold and microsecond timestamps), upserts replace, evidence is grouped per analysis, receipts are unique per operation and requestId, and old receipts are purged. |
| `store.PostgresClientStoreContractTest` | Postgres 16, `clients` table and `client_id_seq` | The `ClientStoreContract`: unique client ids, lookup by token hash, unknown hash is empty. |
| `store.PostgresTransactionTest` | Postgres transactions, `SELECT ... FOR UPDATE` row locks, V1 constraints | A failed unit of work leaves no analysis and no receipt (rollback). A second unit of work on the same analysis waits for the first and then sees its commit; one on a different analysis does not wait. The schema rejects confidence outside [0, 1], evidence for an unknown analysis, and `minimum_evidence_count` below 1. |
| `service.PostgresAtomicTransitionsTest` | The four services on the Postgres store, many connections at once | The `AtomicTransitionsContract` (finding L5): eight concurrent creates with one requestId make one analysis; evidence racing consensus is either counted or rejected with 409 (20 rounds); eight concurrent finalizes with different requestIds finalize once; a receipt written by one service instance answers a replay from another (a restart). |
| `PostgresApplicationTest` | The whole application on the `postgres` profile: Spring wiring, Flyway on startup, bearer-token filter, Spring MVC, both Postgres stores | The profile wires `JdbcStrataStore` and `JdbcClientStore`; Flyway recorded V1; the full workflow over HTTP writes one analysis, two evidence rows, one consensus, one decision and four receipts; evidence after finalize is 409; a replay is answered from the stored receipt and a changed body is 409; an unknown token is 401. |

The in-memory counterparts (`InMemoryStoreContractTest`, `InMemoryClientStoreContractTest`,
`InMemoryAtomicTransitionsTest`) run the same contracts on every build, so both stores are held
to one specification.
