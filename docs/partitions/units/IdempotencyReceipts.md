# Equivalence partitions: idempotency receipts

Code: receipts in `com.strata.store.StrataStore` (`findReceipt`, `saveReceipt`,
`purgeReceiptsBefore`), `ReceiptRetention`, and their use in `AnalysisService`,
`EvidenceService` and `DecisionService` (W2, issue #31; findings L5 and L11).

Tests: store rows run on both stores through `StrataStoreContract`
(`InMemoryStoreContractTest`, `PostgresStoreContractTest`). Concurrency rows run on both through
`AtomicTransitionsContract` (`InMemoryAtomicTransitionsTest`, `PostgresAtomicTransitionsTest`).
Service rows that existed before W2 are listed with their original test.

AI-assisted (Claude Code); see `docs/ai-usage/tushar-mittal.md`.

## Store

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| `saveReceipt(client, op, req, id)` | IR1 | New operation and requestId | Yes | `create-analysis`, `req-1`, `ana-1` | `true`; `findReceipt` returns `ana-1` | `StrataStoreContract.receiptIsFoundByOperationAndRequestId` |
| `saveReceipt` | IR2 | Same operation and requestId again | No | `req-1` with `ana-2` | `false`; still `ana-1` | `StrataStoreContract.secondReceiptForTheSameRequestIsRefusedAndKeepsTheFirst` |
| `saveReceipt` | IR3 | Same requestId, other operation | Yes | `submit-evidence`, `req-1` | `true`; each operation keeps its own id | `StrataStoreContract.sameRequestIdIsIndependentPerOperation` |
| `saveReceipt` | IR3a | Same operation and requestId from another client | Yes | `cli-owner` and `cli-other`, both `req-1` | `true` for both; each client finds its own record | `StrataStoreContract.receiptsOfDifferentClientsAreIndependent` |
| `findReceipt` | IR4 | Unknown requestId, or known one under another operation | Yes | `req-2`; `submit-evidence` + `req-1` | Empty | `StrataStoreContract.receiptIsFoundByOperationAndRequestId` |
| `purgeReceiptsBefore(cutoff)` | IR5 | Cutoff before every receipt | Yes | now − 1 hour | `0` deleted | `StrataStoreContract.receiptsCreatedBeforeTheCutoffAreDeleted` |
| `purgeReceiptsBefore(cutoff)` | IR6 | Cutoff after every receipt | Yes | now + 1 hour | `2` deleted; lookups empty | `StrataStoreContract.receiptsCreatedBeforeTheCutoffAreDeleted` |

## Retention

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| Receipt age at purge | IR7 | Inside the retention period | Yes | 29 days with a 30-day retention; 0 days with the system clock | Kept | `ReceiptRetentionTest.keepsReceiptsInsideTheRetentionPeriod`, `productionConstructorUsesTheSystemClock` |
| Receipt age at purge | IR8 | Past the retention period | Yes | 31 days with a 30-day retention | Deleted | `ReceiptRetentionTest.deletesReceiptsOlderThanTheRetentionPeriod` |
| requestId after purge | IR9 | Receipt deleted | Yes | `req-1` sent again | Treated as new: `201`-style create, new `analysisId`, `replayed = false` | `ReceiptExpiryTest.requestIdIsNewAgainAfterItsReceiptIsPurged` |

## Services

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| Repeated requestId | IR10 | Same body | Yes | identical create, evidence or finalize | Original record, nothing new saved | `AnalysisServiceTest.repeatedRequestIdWithSameBodyReturnsOriginalWithoutCreating`, `EvidenceServiceTest.retryReturnsOriginalEvenAfterAnalysisCloses`, `DecisionServiceTest.repeatedRequestIdReturnsOriginalDecision` |
| Repeated requestId | IR11 | Different body or analysis | No | other topic; other analysis; other `consensusResultId` | `409` | `AnalysisServiceTest.repeatedRequestIdWithDifferentTopicIsRejected`, `EvidenceServiceTest.incompatibleRetryIsConflict`, `DecisionServiceTest.repeatedRequestIdForDifferentAnalysisIsRejected` |
| Lost receipt race | IR12 | Same body | Yes | first lookup misses, claim fails | Answered from the winner's record, `replayed = true` | `ReceiptRaceTest.createAnalysisThatLosesTheRaceReplaysTheWinner` |
| Lost receipt race | IR13 | Different body or analysis | No | create with other topic; evidence or finalize for another analysis | `409`; no second record | `ReceiptRaceTest.createAnalysisThatLosesTheRaceWithOtherBodyIsRejected`, `submitEvidenceThatLosesTheRaceForAnotherAnalysisIsRejected`, `finalizeThatLosesTheRaceForAnotherAnalysisIsRejected` |
| Concurrent requests | IR14 | Eight creates with one requestId at once | Yes | `req-same` × 8 | One analysis; seven replays with its id | `AtomicTransitionsContract.sameRequestIdSentConcurrentlyCreatesOneAnalysis` |
| Restart | IR15 | Replay to a new service instance on the same store | Yes | `req-restart` | Original analysis, `replayed = true` | `AtomicTransitionsContract.receiptsOutliveTheServiceThatWroteThem` |

## Atomic transitions (L5)

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| Evidence and consensus at once | A1 | Both start together, 20 rounds | Yes | minimum count 1, one existing piece of evidence | Evidence accepted and counted (2), or rejected with `409` and not counted (1); never accepted but uncounted | `AtomicTransitionsContract.evidenceRacingConsensusIsEitherCountedOrRejected` |
| Finalizes at once | A2 | Eight different requestIds | Yes | `dec-0` … `dec-7` | One succeeds; seven get `409`; one decision stored | `AtomicTransitionsContract.concurrentFinalizesWithDifferentRequestIdsFinalizeOnce` |
| Finalizes at once | A3 | Eight identical calls (same `requestId`, same body) | Yes | `dec-same` | Every call answers with the same decision; no error; one decision stored | `AtomicTransitionsContract.identicalConcurrentFinalizesGiveOneDecision` |
