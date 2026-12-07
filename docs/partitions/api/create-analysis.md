# Equivalence partitions: `POST /analyses` (Create Analysis)

Code under test: `AnalysisController`, `AnalysisService.createAnalysis`.
Status codes come from `GlobalExceptionHandler` (400 invalid, 404 not found, 409 conflict,
422 cannot process) and from `AnalysisController` (201 created, 200 replay).

Unit tests below are in `AnalysisServiceTest`; request-binding tests (malformed JSON, wrong types)
are in `AnalysisControllerTest`. "no test yet" marks a partition that has no test
today; those are the to-do list for the follow-up test PR (#41, part B).

Rows marked **after #62** describe the fix for finding L2. The behavior and its tests are in
PR #62 and are not on `main` until it merges.

AI disclosure: drafted with Claude Code from the code and the existing tests, then checked by the
author. See `docs/ai-usage/`.

## Request body

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| body | B1 | present, well-formed JSON object | valid | `{"requestId":"r","topic":"t"}` | 201 | `createsOpenAnalysis` |
| body | B2 | missing (null) | invalid | no body | 400 | `rejectsNullBody` (service), `AnalysisControllerTest.missingBodyReturns400` |
| body | B3 | malformed JSON or not an object | invalid | `{`, `not-json`, `[]`, `"text"` | 400 | `AnalysisControllerTest.malformedBodyReturns400` |

## requestId (client-made idempotency key)

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| requestId | R1 | missing | invalid | null | 400 | `rejectsMissingRequestId` |
| requestId | R2 | blank | invalid | `""`, `" "` | 400 | `rejectsMissingRequestId` |
| requestId | R3 | non-blank, never seen before | valid | `req-1` | 201 | `createsOpenAnalysis`, `differentRequestIdsCreateSeparateAnalyses` |
| requestId | R4 | seen before, identical body | valid (replay) | same `requestId`, topic, description and count | 200, same `analysisId` | `repeatedRequestIdReturnsOriginalWithoutCreating` |
| requestId | R5 | seen before, different body | invalid | same `requestId`, other topic / description / count | 409 | **after #62:** `repeatedRequestIdWithDifferentTopicIsRejected`, `...DifferentDescriptionIsRejected`, `...DifferentMinimumEvidenceCountIsRejected` |
| requestId | R6 | seen before, count omitted vs explicit default 1 | valid (replay) | `null` then `1` | 200 | **after #62:** `omittedMinimumEvidenceCountMatchesExplicitDefault` |
| requestId | R7 | previous call with this id was rejected (400) | valid | invalid call, then a valid call with the same id | 201 | `invalidRequestDoesNotConsumeRequestId` |

Note on R4 today: `main` still has a test that sends a *different* body on replay and expects 200.
That is the L2 bug written as a test; #62 replaces it.

## topic

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| topic | T1 | missing | invalid | null | 400 | `rejectsMissingTopic` |
| topic | T2 | blank | invalid | `""` (`" "` is blank too) | 400 | `rejectsMissingTopic` (`" "` has no test yet) |
| topic | T3 | non-blank | valid | `topic` | 201 | `createsOpenAnalysis` |
| topic | T4 | very long | unspecified | 10,000 characters | no maximum in the code | no test yet; needs a team decision (see below) |

## description

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| description | D1 | omitted or null | valid | null | 201, stored as null | no test yet (the test helper always sends `desc`) |
| description | D2 | present | valid | `desc` | 201, stored | `createsOpenAnalysis` |

## minimumEvidenceCount

Boundary rule: the smallest meaningful value is 1 (consensus needs at least one piece of
evidence). Fixed in L1 (PR #61, merged).

| Input | Id | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| minimumEvidenceCount | M1 | below minimum | invalid | -1 | 400 | `rejectsNegativeMinimumEvidenceCount` |
| minimumEvidenceCount | M2 | just below minimum | invalid | 0 | 400 | `rejectsZeroMinimumEvidenceCount` |
| minimumEvidenceCount | M3 | at minimum | valid | 1 | 201 | `acceptsMinimumEvidenceCountAtLowerBoundary` |
| minimumEvidenceCount | M4 | above minimum | valid | 2 | 201 | `acceptsMinimumEvidenceCountAboveLowerBoundary` |
| minimumEvidenceCount | M5 | omitted | valid | null, default 1 | 201, count is 1 | `defaultsMinimumEvidenceCountToOne` |
| minimumEvidenceCount | M6 | not a number | invalid | `"two"`, `true`, `[]` | 400 | `AnalysisControllerTest.nonNumericMinimumEvidenceCountReturns400` |
| minimumEvidenceCount | M7 | decimal number | unspecified | 1.5 | **201, stored as 1** (the default JSON settings cut the decimal part). It is not rejected | `AnalysisControllerTest.decimalMinimumEvidenceCountIsTruncatedToday` (records today's behavior, not a requirement); needs a team decision (see below) |
| minimumEvidenceCount | M8 | very large | valid? | 2,147,483,647 | accepted today; an analysis can then never reach consensus | no test yet; needs a team decision (see below) |

## Open questions for the team

1. **T4:** should `topic` have a maximum length? `POST /clients` limits `name` to 100 characters.
2. **M8:** should `minimumEvidenceCount` have an upper limit? Today `Integer.MAX_VALUE` is accepted.
3. **M7:** should a decimal like 1.5 be rejected with 400? Today it is silently cut to 1. Rejecting it
   would mean turning off `ACCEPT_FLOAT_AS_INT` in Jackson, which changes every endpoint, so it
   needs a decision before anyone changes it. (Found in review of PR #65, not by reading the code.)

These are cases the spec does not decide; none is a confirmed bug.
