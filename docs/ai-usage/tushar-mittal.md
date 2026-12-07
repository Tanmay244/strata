# AI usage: Tushar Mittal

One file per person. Record real numbers from the tool.

This file covers iteration 2, workstream W2 (persistence, issues #29 to #33).

## Summary

| Tool | Source / version | Total tokens (input + output) | How measured |
| --- | --- | --- | --- |
| Claude Code (desktop app) | `claude-opus-5-5` | TODO(Tushar): fill in from `/cost` before merge | `/cost` |

Human review: TODO(Tushar): describe what you read and re-ran yourself before approving each PR.

## Sessions

| Date | Tool | Purpose | Files touched | Tokens | Key prompts |
| --- | --- | --- | --- | --- | --- |
| 2026-12-07 | Claude Code | #29: `StrataStore` interface, Postgres stores, store contract tests | `store/StrataStore.java`, `store/JdbcStrataStore.java`, `store/JdbcClientStore.java`, `store/InMemory*Store.java`, `common/Timestamps.java`, services (constructor type), `application*.properties`, `pom.xml`, `store/*Contract*.java` | TODO | "Lets start each one and post PRs for each" (with the W2 plan for #29 to #33) |
| 2026-12-07 | Claude Code | #30: Flyway migration, docker-compose, README | `db/migration/V1__create_tables.sql`, `docker-compose.yml`, `README.md`, `pom.xml` | TODO | same session |
| 2026-12-07 | Claude Code | #31: receipts in the store, analysis locking (L5), evidence index and receipt retention (L11) | `store/*`, `service/AnalysisService.java`, `EvidenceService.java`, `ConsensusService.java`, `DecisionService.java`, `common/ReceiptTakenException.java`, `StrataApplication.java`, tests | TODO | same session |
| 2026-12-07 | Claude Code | #32: tests against a real Postgres (Testcontainers or a local database) | `PostgresTestDatabase.java`, `Postgres*Test.java`, `docs/testing/external-integration.md` | TODO | same session |
| 2026-12-07 | Claude Code | #33: partition docs and unit tests for store, receipts and models | `docs/partitions/units/StrataStore.md`, `IdempotencyReceipts.md`, `Models.md`, `EvidenceOrderingTest.java`, `TimestampsTest.java`, `ReceiptExpiryTest.java`, display names on the contract tests | TODO | same session |

## Code marked as AI-generated or AI-assisted

| File | Marker |
| --- | --- |
| `store/StrataStore.java`, `store/JdbcStrataStore.java`, `store/JdbcClientStore.java`, `store/ReceiptRetention.java`, `common/Timestamps.java`, `common/ReceiptTakenException.java` | `AI-assisted (Claude Code)` in the class comment |
| `store/InMemoryStore.java`, `service/AnalysisService.java`, `EvidenceService.java`, `ConsensusService.java`, `DecisionService.java` | class comment names the W2 changes as AI-assisted (Claude Code) |
| `db/migration/V1__create_tables.sql`, `docker-compose.yml` | `AI-assisted (Claude Code)` comment at the top |
| All new test classes (`*Contract.java`, `*ContractTest.java`, `Postgres*Test.java`, `ReceiptRaceTest`, `ReceiptRetentionTest`, `ReceiptExpiryTest`, `EvidenceOrderingTest`, `TimestampsTest`, `PostgresTestDatabase`) | `AI-generated (Claude Code)` in the class comment |
| `AnalysisServiceTest`, `DecisionServiceTest` | comment on the `@Spy` store field |
| `docs/testing/external-integration.md`, `docs/partitions/units/StrataStore.md`, `IdempotencyReceipts.md`, `Models.md` | note under the title |

## What the AI got wrong, and how it was caught

- `ReceiptRetention` had two constructors, so Spring could not create it and every
  `@SpringBootTest` failed. Caught by the test run; fixed with `@Autowired` on the public one.
- Two lost-race tests simulated a race on the same analysis, which the analysis lock makes
  impossible; they failed for that reason. Removed, and the class comment explains why only
  cross-analysis races are tested.
- The in-memory evidence index used the saved object's analysis id to find the old group. A
  caller that changes the analysis on the object the store returned left a stale entry behind.
  Caught by the new partition test ST8; fixed by remembering where each id was indexed.
- Checkstyle rejected a few long lines, test names with two capitals in a row, and a variable
  declared too far from its use.
