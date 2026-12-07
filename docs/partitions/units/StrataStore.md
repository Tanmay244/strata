# Equivalence partitions: StrataStore and ClientStore

Code: `com.strata.store.StrataStore`, `InMemoryStore`, `JdbcStrataStore`; `ClientStore`,
`InMemoryClientStore`, `JdbcClientStore`.

Tests: the shared contracts `StrataStoreContract` and `ClientStoreContract` run once per
implementation, so every row below is checked against both stores:
`InMemoryStoreContractTest` and `PostgresStoreContractTest`, `InMemoryClientStoreContractTest` and
`PostgresClientStoreContractTest`. Rows marked *Postgres only* are in `PostgresTransactionTest`,
because the in-memory store has no rollback, row locks or schema. The Postgres classes run
against a real database (see `docs/testing/external-integration.md`) and are skipped without one.

Receipt rows (`IR*`) are in [IdempotencyReceipts.md](IdempotencyReceipts.md).

AI-assisted (Claude Code); see `docs/ai-usage/tushar-mittal.md`.

## StrataStore

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| `newId(prefix)` | ST1 | Two calls, different prefixes | Yes | `ana`, `ev` | Each starts with `<prefix>-`; the numbers differ (one sequence for all prefixes) | `newIdsAreUniqueAndCarryTheirPrefix` |
| `saveAnalysis` | ST2 | New id | Yes | All fields set, status `OPEN`, microsecond timestamp | Found with every field equal, including `createdAt` | `savedAnalysisRoundTripsEveryField` |
| `saveAnalysis` | ST3 | Known id | Yes | Same analysis with status `READY` | Replaced; the stored status is `READY` | `savingAnAnalysisAgainReplacesIt` |
| `saveAnalysis` | ST4 | Optional field missing | Yes | `description = null` | Stays `null` (not `""`) | `analysisWithoutDescriptionKeepsNull` |
| `findAnalysis` | ST5 | Unknown id | Yes | `ana-404` | Empty | `unknownAnalysisIsEmpty` |
| `saveEvidence` | ST6 | New id | Yes | Nested metadata `{"checks": [...], "build": 42}`, confidence `0.9` | Found with every field equal, metadata structurally equal | `savedEvidenceRoundTripsEveryField` |
| `saveEvidence` | ST7 | Known id, same analysis | Yes | Same evidence, status `REJECTED` | Replaced; still one row for the analysis | `savingEvidenceAgainReplacesIt` |
| `saveEvidence` | ST8 | Known id, other analysis | Yes | Evidence moved from analysis A to B | Gone from A's group, present in B's | `evidenceSavedUnderAnotherAnalysisMovesGroups` |
| `findEvidenceByAnalysis` | ST9 | Zero, one, two rows | Yes | 2 for A, 1 for B, 0 for `ana-404` | Sizes 2, 1 and 0 | `evidenceIsGroupedByAnalysis` |
| `findEvidence` | ST10 | Known and unknown id | Yes | saved id, `ev-404` | Found; empty | `evidenceIsFoundByItsOwnId` |
| `saveConsensus` | ST11 | Second result for the same analysis | Yes | confidence `0.6`, then `0.8` | Only the second is found | `consensusRoundTripsAndIsReplacedPerAnalysis` |
| `findConsensusByAnalysis` | ST12 | Analysis without consensus | Yes | fresh analysis | Empty | `unknownConsensusIsEmpty` |
| `saveDecision` | ST13 | New decision with threshold | Yes | threshold `0.5`, ids `["ev-2","ev-3"]` | Found with every field equal | `decisionRoundTripsEveryField` |
| `saveDecision` | ST14 | Threshold missing | Yes | `null` | Stays `null` | `decisionWithoutThresholdKeepsNull` |
| `saveDecision` / `findDecision` | ST15 | Second decision for the same analysis | Yes | threshold `null`, then `0.5` | Second found by analysis and by id; first id is empty | `savingDecisionAgainReplacesItAndItsIdLookup` |
| `findDecisionByAnalysis` | ST16 | Analysis without decision | Yes | fresh analysis | Empty | `unknownDecisionIsEmpty` |
| `inTransaction` / `inAnalysisTransaction` | ST17 | Work returns a value | Yes | known analysis, `ana-404` | The work's result is returned in both cases | `transactionsReturnTheirWorkResult` |
| `inTransaction` | ST18 | Work throws after writing (*Postgres only*) | No | receipt and analysis saved, then an exception | Exception propagates; neither row exists | `PostgresTransactionTest.failedUnitOfWorkLeavesNothingBehind` |
| `inAnalysisTransaction` | ST19 | Same analysis while another unit holds it (*Postgres only*) | Yes | second unit started while the first waits | Second waits, then sees the first's commit (`READY`) | `PostgresTransactionTest.secondUnitOfWorkOnTheSameAnalysisWaitsForTheFirst` |
| `inAnalysisTransaction` | ST20 | Different analysis while another unit holds one (*Postgres only*) | Yes | `ana-2` while `ana-1` is held | Runs without waiting | `PostgresTransactionTest.unitsOfWorkOnDifferentAnalysesDoNotWait` |
| Schema | ST21 | Values the services never write (*Postgres only*) | No | confidence `1.5`; evidence for `ana-404`; minimum count `0` | `DataIntegrityViolationException` | `PostgresTransactionTest.schemaRejectsConfidenceOutsideZeroToOne`, `schemaRejectsEvidenceForAnUnknownAnalysis`, `schemaRejectsMinimumEvidenceCountBelowOne` |

## ClientStore

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| `newClientId` | C1 | Two calls | Yes | — | Both start with `cli-` and differ | `clientIdsAreUniqueAndPrefixed` |
| `save` / `findByTokenHash` | C2 | Known hash | Yes | 64-character hash of `a` | The saved client | `savedClientIsFoundByTokenHash` |
| `findByTokenHash` | C3 | Unknown hash | Yes | 64-character hash of `b` | Empty | `unknownTokenHashIsEmpty` |
