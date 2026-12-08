# Equivalence partitions: `POST /analyses/{analysisId}/decision` (Finalize Decision)

Code under test: `DecisionController`, `DecisionService.finalizeDecision`.
Status codes come from `GlobalExceptionHandler` (400 invalid, 404 not found, 409 conflict,
422 cannot process). Success is always 200, for the first call and for a replay.

Unit tests below are in `DecisionServiceTest`. "no test yet" marks a partition with no test
today; those are the to-do list for the follow-up test PR (#41, part B).

The fixes for L3 and #35 (per-client ownership) are on `main`. A request id belongs to the client
that sent it, and an analysis belongs to the client that created it.

AI disclosure: drafted with Claude Code from the code and the existing tests, then checked by the
author. See `docs/ai-usage/`.

## Order of checks

The service checks in this order, and the first failure decides the status code. A test for a
later check must make every earlier check pass.

1. body present (400)
2. `requestId` present (400)
3. `consensusResultId` present (400)
4. `minimumConfidenceThreshold` in range (400)
5. replay of a known `requestId` from this client, before any ownership check: the same
   analysis and body returns the original decision (200); a different analysis,
   `consensusResultId` or threshold returns 409
6. analysis exists and was created by this client (404 otherwise, with the unknown-id text)
7. analysis not already FINALIZED (409)
8. a consensus result exists for the analysis (422)
9. `consensusResultId` matches that consensus (422)
10. consensus confidence is not below the threshold (422)

## Request body and ids

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| body | B1 | missing (null) | invalid | no body | 400 | `rejectsNullBody` |
| body | B2 | malformed JSON or not an object | invalid | `not-json` | 400 | no test yet (controller level) |
| requestId | R1 | missing or blank | invalid | null, `""` | 400 | `rejectsMissingRequestId` |
| consensusResultId | C1 | missing or blank | invalid | null, `""` | 400 | `rejectsMissingConsensusResultId` |

## minimumConfidenceThreshold

The valid range is 0 to 1 inclusive. The check against the consensus score is "score below
threshold fails"; a score exactly equal to the threshold passes.

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| threshold | T1 | below range | invalid | -0.1 | 400 | `rejectsThresholdOutOfRange` |
| threshold | T2 | above range | invalid | 1.1, 1.5 | 400 | `rejectsThresholdOutOfRange` (1.5) |
| threshold | T3 | at lower bound | valid | 0.0 | 200 | no test yet |
| threshold | T4 | at upper bound | valid | 1.0 | 200 only if consensus score is 1.0, else 422 | no test yet |
| threshold | T5 | omitted | valid | null | 200, no threshold check | `skipsThresholdCheckWhenNotSupplied` |
| threshold | T6 | consensus score above threshold | valid | score 0.67, threshold 0.5 | 200 | `finalizesDecisionFromConsensus` |
| threshold | T7 | consensus score equal to threshold | valid | score 0.67, threshold 0.67 | 200 | `acceptsScoreExactlyAtThreshold` |
| threshold | T8 | consensus score below threshold | invalid | score 0.67, threshold 0.9 | 422, analysis stays READY | `rejectsConfidenceBelowThreshold` |
| threshold | T9 | not a number (NaN) | invalid | NaN | 400 | no test yet; JSON cannot carry NaN, so this is a unit-level case only |

The threshold the client sent is kept on the decision, so a retry with a different threshold is a
conflict (I4).

## Analysis and consensus state

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| analysisId | A1 | unknown id | invalid | `ana-999` | 404 | `rejectsUnknownAnalysis` |
| analysis status | S1 | READY (consensus computed, not finalized) | valid | READY | 200, analysis becomes FINALIZED | `finalizesDecisionFromConsensus` |
| analysis status | S2 | already FINALIZED, new `requestId` | invalid | second finalize with a different `requestId` | 409 | `rejectsAlreadyFinalizedAnalysis` |
| consensus | K1 | none computed yet | invalid | analysis with no consensus | 422 | `rejectsWhenNoConsensusExists` |
| consensusResultId | K2 | does not match the analysis's consensus | invalid | id of another analysis's consensus | 422 | `rejectsMismatchedConsensusResultId` |

## Idempotency (same `requestId` sent again)

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| requestId | I1 | seen before, same analysis and same body | valid (replay) | identical retry | 200, same `decisionId` | `repeatedRequestIdReturnsOriginalDecision`, `repeatedRequestIdWithSameThresholdReturnsOriginalDecision` |
| requestId | I2 | seen before, **different analysisId** | invalid | retry aimed at another analysis | 409 | `repeatedRequestIdForDifferentAnalysisIsRejected` |
| requestId | I3 | seen before, different `consensusResultId` | invalid | retry with another consensus id | 409 | `repeatedRequestIdWithDifferentConsensusResultIdIsRejected` |
| requestId | I4 | seen before, different threshold | invalid | retry with another threshold | 409 | `repeatedRequestIdWithDifferentThresholdIsRejected`, `repeatedRequestIdThatAddsThresholdIsRejected` |
| requestId | I5 | two identical calls (same `requestId`, same body) at the same moment | valid | concurrent retry | one decision only | **no test yet.** `ReceiptRaceTest.finalizeThatLosesTheRaceForAnotherAnalysisIsRejected` uses a different analysis, and `AtomicTransitionsContract.concurrentFinalizesWithDifferentRequestIdsFinalizeOnce` uses different request ids |

## Client and ownership

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| token | K1 | missing, malformed or unknown | invalid | no header, `Bearer unknown` | 401 before anything else | `ApiBoundaryTest` H1 to H3 |
| client | K2 | owner of the analysis | valid | analysis created by the caller | as in the tables above | `ClientScopingServiceTest.ownerCanUseEveryOperation` |
| client | K3 | another client | invalid | analysis created by someone else | 404, same text as an unknown id; the analysis is not changed | `ClientScopingServiceTest.otherClientIsTreatedLikeAnUnknownId`, `rejectedStrangerCallLeavesTheAnalysisUntouched`, `ClientScopingApiTest.strangerGetsTheSameAnswerAsForAnUnknownId`, `ownerKeepsWorkingAfterStrangerIsRejected` |
| client | K4 | two clients, same `requestId`, own analyses | valid | `d1` from both | 200 for each, two different `decisionId`s | `ClientScopingServiceTest.sameDecisionRequestIdFromTwoClients` |
| client | K5 | another client sends the owner's `requestId` after the owner has finalized | invalid | owner's `d1` against the owner's analysis | 404, never the owner's decision | **no test yet for Finalize.** Submit Evidence is covered by `ClientScopingServiceTest.strangerReusingAnOwnersRequestIdGetsNotFound`. `ClientScopingApiTest.ownerKeepsWorkingAfterStrangerIsRejected` sends the stranger's request before the owner has finalized, so it does not cover this |

## Open questions for the team

1. **T4:** with threshold 1.0 and a score of 0.9999, the call fails with 422. This is correct,
   but confirm the team wants "equal passes" (T7) rather than "equal fails".

## To add in the follow-up test PR (#41, part B)
- **I5:** two identical Finalize calls at the same moment give one decision and one replay.
- **K5:** after the owner has finalized, another client sending the same `requestId` gets 404.
