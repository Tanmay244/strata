# AI usage: Siri Du

One file per person. Record real numbers from the tool.

Iteration 1 usage (M2) is in [`docs/m2-ai-usage.md`](../m2-ai-usage.md). This file covers
iteration 2.

## Summary

| Tool | Source / version | Total tokens (input + output) | How measured |
| --- | --- | --- | --- |
| Claude Code (CLI) | claude.ai/code; `claude-sonnet-5-5` | 489.6k (26.5k input + 463.1k output) | `/cost`, 2026-12-07 (evening) |
| Claude Code (CLI), background tasks | `claude-haiku-5-5` | 8.9k (8.9k input + 19 output) | `/cost`, 2026-12-07 (evening) |
| **Total** | | **about 498.5k** | |

Earlier measurements, kept for reference: 2026-12-02, about 216.8k in total (Sonnet 5.5: 15.3k input
+ 192.6k output; Haiku 5.5: 8.9k); 2026-12-07 (afternoon), about 401.1k in total (Sonnet 5.5: 22.3k input +
369.9k output; Haiku 5.5: 8.9k). The figure above is the last reading and covers all the work in
this file.

Other numbers from the same `/cost` output, which are not part of the input + output total:
138.3M cache-read tokens and 1.4M cache-write tokens (the long conversation is re-read from the
prompt cache on each request; 99% of input tokens came from cache). Estimated cost $24.17, 421
requests, 1h 13m 12s of API time over a wall-clock span of 18 days 9 hours (one long session,
2026-11-19 to 2026-12-07). `/cost` counts this computer only.

Human review: every change was read by me before the commit. I ran `mvn clean verify` on the L1,
L2 and L3 changes myself. For #34 and #35 the AI ran it first and I re-ran it. For the review of
Tushar's PRs #88 and #89 the AI ran them against a real Postgres through Docker on my machine and I
used the results in my review comments. Each change went through a pull request with a named
reviewer.

## Sessions

Dates are commit dates from `git log`. The last column summarizes what I asked for in English; it
does not quote the chat. `/cost` reports one total for the whole session, so tokens are not split per row; the total
above covers all of them.

| Date | Tool | Purpose | Files touched | Tokens | Key prompts (summary) |
| --- | --- | --- | --- | --- | --- |
| 2026-11-19 | Claude Code | Setup: CI workflow, review rules, PR and issue templates, static-analysis baseline, AI-assisted logic review (findings L1 to L13), team table, README board link | `.github/**`, `CONTRIBUTING.md`, `pom.xml`, `pmd-ruleset.xml`, `reports/**`, `docs/team.md`, `README.md` (PR #16) | in total above | Asked for the baseline static analysis and the setup files, then for an AI-assisted review of the code for logic bugs. |
| 2026-12-01 | Claude Code | Learning session (guided Q&A) on status codes, idempotency, `requestId` vs `analysisId`, partitions; no code | none | in total above | Asked for a guided learning session, in English, before any coding. |
| 2026-12-01 | Claude Code | L1: reject `minimumEvidenceCount` below 1 | `AnalysisService.java`, `AnalysisServiceTest.java`, `README.md` (PR #61) | in total above | Asked for the L1 change to be made, with the build run by me. |
| 2026-12-01 | Claude Code | L2: 409 when a `requestId` is reused with a different body | `AnalysisService.java`, `AnalysisServiceTest.java`, `README.md` (PR #62) | in total above | Asked for the L2 change, following a written list of steps. |
| 2026-12-01 | Claude Code | L3: 409 when a Finalize `requestId` is reused for a different request | `FinalDecision.java`, `DecisionService.java`, `DecisionServiceTest.java`, `README.md` (PR #63) | in total above | Chose the design option for L3 and asked for the change. |
| 2026-12-01 | Claude Code | #34 design note and implementation: `POST /clients`, bearer-token filter | `docs/design/0001-client-identity.md`, `auth/`, `model/Client.java`, `dto/`, `store/Client*`, `service/ClientService.java`, `controller/ClientController.java`, tests, `README.md` (PR #64) | in total above | Asked for the #34 design note as a file, then for the implementation and a pull request. |
| 2026-12-02 | Claude Code | Reviewed Tushar's merge of `main` into the L2 branch; partition docs for Create Analysis and Finalize Decision (#41, part A) | `docs/partitions/api/*.md` (PR #65) | in total above | Asked whether Tushar's conflict resolution was correct, then for the partition-document PR. |
| 2026-12-02 | Claude Code | AI usage log (this file) | `docs/ai-usage/siri-du.md` (PR #66) | in total above | Asked for a draft of this log, then to add the real `/cost` numbers. |
| 2026-12-07 | Claude Code | Answered reviewer feedback on #65: row M6 was wrong (`1.5` is accepted and stored as 1, not rejected); ran it to confirm and added request-binding tests | `docs/partitions/api/create-analysis.md`, `AnalysisControllerTest.java` (PR #65) | in total above | Asked to fix the #65 review comment: confirm the real behavior of the decimal case and correct the document and tests. |
| 2026-12-07 | Claude Code | Reviewed Tushar's persistence stack #85 to #89: read the diffs, ran each build with Docker against a real Postgres 16. Found that the 39 Postgres tests are skipped in GitHub CI (Docker API version too old for Testcontainers) and that #35 needed two seeded clients in the test database | review comments only | in total above | Asked which of Tushar's five PRs could be approved and merged and which had to wait; asked for a local run of #88 and #89. |
| 2026-12-07 | Claude Code | Re-landed the Flyway migration on `main` after #86 was merged into a stacked branch by mistake (cherry-pick, diff compared with #86) | `V1__create_tables.sql`, `docker-compose.yml`, `pom.xml`, `README.md` (PR #90) | in total above | Chose the option to re-land the migration on `main` by cherry-picking it. |
| 2026-12-07 | Claude Code | #35: design note, then per-client request ids and private analyses; adapted Tushar's Postgres tests to the new signatures | `docs/design/0002-per-client-scoping.md`, five services and controllers, `Analysis`, `StrataStore` and both stores, `TestClients.java`, `ClientScopingServiceTest.java`, `ClientScopingApiTest.java`, README (PR #93) | in total above | Asked to start #35 (design note first, then the implementation) and approved pushing it. |
| 2026-12-07 | Claude Code | Found why the 39 Postgres tests were skipped in CI (Testcontainers 1.19.8 speaks Docker API 1.32, the runner needs 1.40 or newer) and bumped it; confirmed in the CI log that all five Postgres test classes ran, `Skipped: 0` | `pom.xml` (PR #95) | in total above | Asked to make the Postgres tests run in CI first, then asked for a clearer explanation of the Docker API versions. |
| 2026-12-07 | Claude Code | #39 (L7): one `{"error": "..."}` body for every endpoint; format test over HTTP, handler tests, partition document, README and Postman updates | `GlobalExceptionHandler.java`, `ConflictController.java`, `ErrorResponseFormatTest.java`, `GlobalExceptionHandlerTest.java`, `docs/partitions/api/error-responses.md`, `README.md`, `postman/Strata.postman_collection.json` (PR #96) | in total above | Chose `{"error": "message"}` as the single error format and asked to start #39. |
| 2026-12-07 | Claude Code | Answered Owin's reviews of #96 (Accept-header bug in the unified error handler, stale Postman assertions) and #65 (Finalize Decision partition rows I5, K5 and the order of checks) | `GlobalExceptionHandler.java`, `ErrorResponseFormatTest.java`, `postman/Strata.postman_collection.json`, `docs/partitions/api/finalize-decision.md` (PRs #96, #65) | in total above | Asked what to do once #96 was approved, and to answer the review comments on #65 and #96. |
| 2026-12-07 | Claude Code | #41 part B: tests for identical concurrent finalizes (on both stores), a stranger reusing a finalized `requestId`, whitespace-only topic, null description, malformed Finalize JSON, threshold 1.0 with score 1.0, NaN threshold; partition ids in the display names after three review rounds | `AtomicTransitionsContract.java`, `ClientScopingServiceTest.java`, `AnalysisServiceTest.java`, `DecisionServiceTest.java`, `ErrorResponseFormatTest.java`, `docs/partitions/api/*.md`, `docs/partitions/units/IdempotencyReceipts.md` (PR #98) | in total above | Asked to write the missing tests, then to answer the remaining review points on #98 (tests, links, display names). |
| 2026-12-07 | Claude Code | AI markers on the classes changed for #35, and this update of the log | class Javadocs, `docs/ai-usage/siri-du.md` | in total above | Asked to update the AI usage log with the work since #94. |

## Code marked as AI-generated

Markers are in the PR listed; files are on `main` once that PR has merged (#61, #63, #64, #65,
#66, #90, #93, #94, #95 and #96 are merged; #98 and this PR are not yet).

| File | Marker | PR |
| --- | --- | --- |
| `src/test/java/com/strata/service/AnalysisServiceTest.java` | comment above the L1 boundary tests (P1 to P4) | #61 (merged) |
| `src/test/java/com/strata/service/AnalysisServiceTest.java` | comment above the L2 tests (R1 to R5) | #62 |
| `src/test/java/com/strata/service/DecisionServiceTest.java` | comment above the L3 tests (D1 to D6) | #63 |
| `model/Client.java`, `store/ClientStore.java`, `service/ClientService.java`, `dto/RegisterClient*.java` | `AI-generated (Claude Code)` in the class comment | #64 |
| `ClientServiceTest`, `InMemoryClientStoreTest`, `ClientControllerTest`, `TokenAuthFilterTest`, `ClientAuthIntegrationTest` | `AI-generated (Claude Code)` in the class comment | #64 |
| `docs/design/0001-client-identity.md`, `docs/partitions/api/*.md` | drafted by Claude Code, checked by me | #64, #65 |
| `AnalysisService.java`, `DecisionService.java` (iteration 1) | `AI-assisted; see docs/m2-ai-usage.md` | already on `main` |
| `docs/design/0002-per-client-scoping.md` | drafted by Claude Code, checked by me | #93 |
| `src/test/java/com/strata/service/ClientScopingServiceTest.java`, `src/test/java/com/strata/api/ClientScopingApiTest.java`, `src/test/java/com/strata/TestClients.java` | `AI-generated (Claude Code)` in the class comment | #93 |
| `src/test/java/com/strata/controller/AnalysisControllerTest.java` | `AI-generated (Claude Code)` in the class comment | #65 |
| the five services, five controllers, `Analysis`, `StrataStore`, `InMemoryStore`, `JdbcStrataStore` | `W3 per-client ownership and request ids (#35) AI-assisted (Claude Code)` in the class Javadoc | this PR (the code itself is in #93) |
| `StrataStoreContract.receiptsOfDifferentClientsAreIndependent` | `// AI-generated (Claude Code)` comment | #93 |
| `GlobalExceptionHandler.java`, `ErrorResponseFormatTest.java`, `GlobalExceptionHandlerTest` (three new tests), `docs/partitions/api/error-responses.md` | `AI-assisted` or `AI-generated (Claude Code)` in the class Javadoc or test comment | #96 |
| `AtomicTransitionsContract.identicalConcurrentFinalizesGiveOneDecision`, `ClientScopingServiceTest.strangerReusingFinalizedRequestIdGetsNotFound`, `AnalysisServiceTest` (T2, D1), `DecisionServiceTest` (T4, T9), `ErrorResponseFormatTest.malformedJsonOnFinalizeDecisionIsBadRequest` | `// AI-generated (Claude Code)` comment above the tests | #98 |

## What the AI got wrong, and how I caught it

- A first draft of the team table dropped my surname; I corrected it from the project proposal.
- In #34 the new filter broke `ConflictControllerTest` (a Spring test slice); fixed by excluding
  the filter in that test only, since the filter has its own tests.
- Checkstyle rejected test names with two capital letters in a row; renamed twice.
- A partition row claimed a null-description test that did not exist; found by re-reading the
  test helper before opening PR #65.
- Row M6 of the same document said `1.5` returns 400. Owin's review caught it; running the call
  showed 201 and the value stored as 1.
- The AI warned that merging a stacked PR whose base is not `main` does not reach `main`, but I
  still merged #86 into the old branch. The migration was missing from `main` until the AI
  re-landed it in #90.
- GitHub CI showed #88 as green, but its 39 Postgres tests were skipped. The AI read the CI log
  and found the Docker API error; the same tests passed when run locally with Docker.
- The first version of #35 broke Tushar's Postgres tests through a foreign key on the owner. The
  AI found it only by running those tests against a real Postgres; the fix seeds the two test
  clients.
- My first version of the unified error handler replaced the reason a service threw with a generic
  one (`Not Found` instead of `Analysis does not exist`). The new format test caught it before the
  PR; the fix reads the reason from the exception.
- The first version of my unified error handler returned an empty 500 when a client sent
  `Accept: text/plain`. Owin reproduced it in review; the fix sets the content type explicitly and a
  test sends four different Accept headers (it fails without the fix).
- Twice (#93 and #95) the AI posted a PR comment saying the branch was synced before its push had
  succeeded, because a teammate had already pushed to the same branch. The push was rejected, the
  AI merged the remote commits and pushed again, and the comment was true afterwards.
- Owin asked for more of the partition documents to be matched by tests and display names in three
  rounds on #98 (missing tests, missing links, missing partition ids in names). Each point was
  correct and fixed.
