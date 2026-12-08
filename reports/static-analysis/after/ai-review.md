# AI-assisted logic review: "after" report

- **Target:** `src/main/java` on `main` at `a76ccdb` (post L1–L13 fix PRs, including
  #61–#64, #31/#35/#39/#47/#53/#60, and related follow-ups).
- **Technique:** same as the before report. Manual-style review by an AI assistant
  (Cursor Agent / Composer). Re-read the services, controllers, DTO validation, store
  locking/receipts, and exception handling for the original L1–L13 issues. No production
  code was changed in this pass.
- **Prompt (summary):** "Re-review the service code for the L1–L13 logic bugs from
  `reports/static-analysis/before/ai-review.md`. For each finding, confirm it is fixed
  or still open. Cite file and test. Do not report style."
- **Verification:** each finding was checked against current code and the automated tests
  named below. A local Maven run of
  `AnalysisServiceTest`, `DecisionServiceTest`, `ConsensusServiceTest`,
  `EvidenceOrderingTest`, `ConflictControllerTest`, `ErrorResponseFormatTest`,
  `ClientScopingServiceTest`, and `InMemoryAtomicTransitionsTest` passed on this revision.
- **Token usage:** record the session's real count in `docs/ai-usage/<name>.md` (W5 #52
  roll-up).
- **Result:** **no remaining findings** from the before report. All thirteen items are
  resolved on current `main`.

## Summary

| ID | Severity | Finding (before) | After status | Owner who fixed |
| --- | --- | --- | --- | --- |
| L1 | High | `minimumEvidenceCount = 0` accepted | **fixed** | W3 |
| L2 | High | Same `requestId`, different payload silently reused | **fixed** | W3 |
| L3 | High | Finalize replay ignored analysis URL and body | **fixed** | W3 |
| L4 | High | Unanimous low-confidence evidence scored 1.0 | **fixed** | W5 |
| L5 | Medium | Separate locks raced on evidence / consensus / finalize | **fixed** | W2 |
| L6 | Medium | Consensus on FINALIZED returned 200; README said 409 | **fixed** | W5 |
| L7 | Medium | Three different error body formats | **fixed** | W3 |
| L8 | Medium | No upper bounds on counts / string lengths | **fixed** | W6 |
| L9 | Low | Evidence IDs sorted as plain text | **fixed** | W4 |
| L10 | Low | `conflictThreshold` accepted Java number suffixes | **fixed** | W4 |
| L11 | Low | Unbounded idempotency maps; full evidence scans | **fixed** | W2 |
| L12 | Medium | Global `requestId` across clients | **fixed** | W3 |
| L13 | Low | README consensus example 0.8 vs code 1.0 | **fixed** | W5 |

## Per-finding verification

### L1. Zero minimum evidence count — fixed
`AnalysisService.createAnalysis` rejects `minimumEvidenceCount < 1` with
`InvalidRequestException` (400). Flyway `V1__create_tables.sql` also enforces
`minimum_evidence_count >= 1`.
Tests: `AnalysisServiceTest.rejectsZeroMinimumEvidenceCount`,
`rejectsNegativeMinimumEvidenceCount`; `ApiBoundaryTest` count boundary.

### L2. Same requestId, different payload — fixed
Create Analysis receipts are store-backed and client-scoped. Replay compares topic,
description, and effective minimum count; mismatch throws `ConflictException` (409).
Tests: `AnalysisServiceTest` R2–R5 partitions; `ClientScopingApiTest` S3.

### L3. Finalize replay ignores analysis / body — fixed
`DecisionService` requires matching `analysisId`, `consensusResultId`, and
`minimumConfidenceThreshold` on replay (including the `ReceiptTakenException` race path).
Tests: `DecisionServiceTest` L3 partitions (different analysis / consensus / threshold).

### L4. Unanimous low confidence scored 1.0 — fixed
`ConsensusService.selectConsensus` returns
`winningWeightShare * averageWinningConfidence` (not weight share alone).
Tests: `ConsensusServiceTest.unanimousLowConfidenceEvidenceDoesNotProduceFullConfidence`
(0.1 + 0.2 → 0.15);
`unanimousEvidenceConfidenceMatchesAverageSourceConfidence` (0.9 + 0.7 → 0.8).

### L5. Separate locks race — fixed
`EvidenceService`, `ConsensusService`, and `DecisionService` run mutations inside
`store.inAnalysisTransaction(...)`. JDBC takes `SELECT ... FOR UPDATE` on the analysis
row; in-memory uses a single store lock for the unit.
Tests: `AtomicTransitionsContract` A1/A2 via `InMemoryAtomicTransitionsTest` /
`PostgresAtomicTransitionsTest`.

### L6. Consensus on FINALIZED returned 200 — fixed
`ConsensusService.computeLocked` rejects `FINALIZED` **before** returning a stored
consensus (`409`, `"Finalized analysis cannot compute consensus"`). README matches.
Tests: `ConsensusServiceTest.rejectsFinalizedAnalysisWithExistingConsensus`.

### L7. Inconsistent error formats — fixed
`GlobalExceptionHandler` returns `{"error":"<message>"}` for custom exceptions,
`ResponseStatusException`, and framework binding errors.
Tests: `ErrorResponseFormatTest` (E1–E15); `GlobalExceptionHandlerTest`.
Docs: `docs/partitions/api/error-responses.md`.

### L8. Unbounded input — fixed
`EvidenceService` enforces `requestId` / `sourceId` / analysis id length 128, claim 4096,
evidence type 64, metadata 8192 UTF-8 bytes, with boundary tests in
`EvidenceServiceTest` / `EvidenceControllerTest`. Create Analysis still documents open
product questions for topic length and a maximum `minimumEvidenceCount`
(`docs/partitions/api/create-analysis.md` T4 / M8); those are deferred team decisions,
not re-opened as logic bugs in this after pass.

### L9. Text sort of evidence ids — fixed
`Evidence.BY_ID` orders by numeric `ev-<n>` sequence, then string id. Used by
`ConflictService` and `ConsensusService`.
Tests: `EvidenceOrderingTest`;
`ConsensusServiceTest.preservesClaimSpellingFromLowestNumericEvidenceId`.

### L10. Number suffixes on conflictThreshold — fixed
`ConflictController.parseThreshold` / `isPlainDecimal` accept only a plain decimal;
reject `0.5d`, `0.5f`, hex floats, and scientific notation.
Tests: `ConflictControllerTest.rejectsInvalidThreshold`.

### L11. Memory growth and scans — fixed
Service-level idempotency maps are gone. Receipts live in `StrataStore` keyed by
`(clientId, operation, requestId)`, with scheduled purge
(`ReceiptRetention` / `strata.idempotency.receipt-retention`, default P30D).
`findEvidenceByAnalysis` is indexed (in-memory map; JDBC `WHERE analysis_id = :id`).
Tests: `StrataStoreContract` receipt/purge cases; `ReceiptExpiryTest`.

### L12. Global requestId across clients — fixed
Tokens identify the client; receipts and create/finalize idempotency are per `clientId`.
Analyses carry `ownerClientId`; other clients see 404.
Tests: `ClientScopingServiceTest` (S1–S6); `ClientScopingApiTest`.

### L13. README consensus example — fixed
With L4, two APPROVE records at 0.9 and 0.7 score `0.8`. README walkthrough and formula
text match the code and
`ConsensusServiceTest.unanimousEvidenceConfidenceMatchesAverageSourceConfidence`.

## Residual notes (not findings)

- Create Analysis upper bounds for `topic` / very large `minimumEvidenceCount` remain
  open product questions in the partition doc (T4 / M8), explicitly marked as not
  confirmed bugs.
- Idempotency receipts grow until retention purge; after purge the same `requestId` is
  treated as new (documented).
- Analysis ids stay sequential (`ana-1`, …); cross-client access is blocked by ownership,
  not by obscurity.

## Conclusion

Re-running the before-report review against current `main` finds **zero remaining L1–L13
issues**. The after static-analysis XML reports (`after/spotbugs.xml`, `after/pmd.xml`)
already show 0 SpotBugs/PMD findings; this file is the matching clean AI logic review.
