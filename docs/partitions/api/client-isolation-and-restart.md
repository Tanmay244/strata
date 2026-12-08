# Equivalence partitions for client isolation and PostgreSQL restart

These HTTP cases extend the [client scoping suite](../../../src/test/java/com/strata/api/ClientScopingApiTest.java)
for [#56](https://github.com/Tanmay244/strata/issues/56). The
[client scoping design](../../design/0002-per-client-scoping.md) defines the ownership and
request-ID partitions. The
[restart test](../../../src/test/java/com/strata/api/ApiPostgresRestartTest.java) uses real
PostgreSQL with the migrations in [#30](https://github.com/Tanmay244/strata/issues/30) and durable
receipts in [#31](https://github.com/Tanmay244/strata/issues/31).

| Input | ID | Partition | Valid? | Representative values | Expected | Test |
| --- | --- | --- | --- | --- | --- | --- |
| Submit Evidence request ID | S4 | Different clients reuse a key | Yes | A and B each use the same key with their own analysis | `200` with distinct evidence IDs, and `200` with the original receipt for each client's retry | `ClientScopingApiTest.sameEvidenceAndDecisionRequestIdsAreScopedToTheClient` |
| Finalize Decision request ID | S5 | Different clients reuse a key | Yes | A and B each use the same key with their own consensus result | `200` with distinct decision IDs, and `200` with the original receipt for each client's retry | `ClientScopingApiTest.sameEvidenceAndDecisionRequestIdsAreScopedToTheClient` |
| Bearer token after restart | P1 | Previously registered client resumes | Yes | Reuse the original token after starting a new process context against the same database | Protected conflicts request returns `200` | `ApiPostgresRestartTest.persistsWorkflowAndReplaysAcrossServiceRestart` |
| Analysis ID after restart | P2 | Stored analysis and evidence remain readable | Yes | Two sources gave opposite claims at confidence `0.8` and `0.4` before restart | Conflicts response contains the original source pair | `ApiPostgresRestartTest.persistsWorkflowAndReplaysAcrossServiceRestart` |
| Write request IDs after restart | P3 | Persisted receipts replay original writes | Yes | Replay original create, submit, and finalize requests using the same token, IDs, and body | `200` with original analysis ID and `FINALIZED` status, original evidence and decision receipts | `ApiPostgresRestartTest.persistsWorkflowAndReplaysAcrossServiceRestart` |

Run the API cases with Java 17. The restart test starts and closes two application contexts on
ephemeral ports. Both use the [external integration test database](../../testing/external-integration.md).
The test uses Testcontainers by default. With Docker unavailable, set `STRATA_TEST_POSTGRES_URL`,
`STRATA_TEST_POSTGRES_USER`, and `STRATA_TEST_POSTGRES_PASSWORD` to a disposable test database.

```bash
mvn test -Dtest=ApiBoundaryTest,ClientScopingApiTest
mvn test -Dtest=ApiPostgresRestartTest
```
