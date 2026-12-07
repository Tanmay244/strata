# AI usage: Siri Du

One file per person. Record real numbers from the tool.

Iteration 1 usage (M2) is in [`docs/m2-ai-usage.md`](../m2-ai-usage.md). This file covers
iteration 2.

## Summary

| Tool | Source / version | Total tokens (input + output) | How measured |
| --- | --- | --- | --- |
| Claude Code (CLI) | claude.ai/code; `claude-sonnet-5-5` | 207.9k (15.3k input + 192.6k output) | `/cost`, 2026-12-02 |
| Claude Code (CLI), background tasks | `claude-haiku-5-5` | 8.9k (8.9k input + 19 output) | `/cost`, 2026-12-02 |
| **Total** | | **about 216.8k** | |

Other numbers from the same `/cost` output, which are not part of the input + output total:
37.2M cache-read tokens and 607.9k cache-write tokens (the long conversation is re-read from the
prompt cache on each request; 98% of input tokens came from cache). Estimated cost $8.11, 151
requests, 29m 31s of API time over a wall-clock span of 13 days 7 hours (one long session,
2026-11-19 to 2026-12-02). `/cost` counts this computer only.

Human review: every change was read by me before the commit. I ran `mvn clean verify` on the L1,
L2 and L3 changes myself. For #34 the AI ran it first and I re-ran it. Each change went through
a pull request with a named reviewer.

## Sessions

Dates are commit dates from `git log`. `/cost` reports one total for the whole session, so tokens are not split per row; the total
above covers all of them.

| Date | Tool | Purpose | Files touched | Tokens | Key prompts |
| --- | --- | --- | --- | --- | --- |
| 2026-11-19 | Claude Code | Setup: CI workflow, review rules, PR and issue templates, static-analysis baseline, AI-assisted logic review (findings L1 to L13), team table, README board link | `.github/**`, `CONTRIBUTING.md`, `pom.xml`, `pmd-ruleset.xml`, `reports/**`, `docs/team.md`, `README.md` (PR #16) | in total above | "run the baseline analysis and draft the setup PR files"; "run the AI-assisted review for the logic bugs" |
| 2026-12-01 | Claude Code | Learning session (guided Q&A) on status codes, idempotency, `requestId` vs `analysisId`, partitions; no code | none | in total above | "use metis or socratics skill ... use eng in the answer" |
| 2026-12-01 | Claude Code | L1: reject `minimumEvidenceCount` below 1 | `AnalysisService.java`, `AnalysisServiceTest.java`, `README.md` (PR #61) | in total above | "do this for me ... let me run and verify" |
| 2026-12-01 | Claude Code | L2: 409 when a `requestId` is reused with a different body | `AnalysisService.java`, `AnalysisServiceTest.java`, `README.md` (PR #62) | in total above | "do this for me: [L2 steps 1 to 3]" |
| 2026-12-01 | Claude Code | L3: 409 when a Finalize `requestId` is reused for a different request | `FinalDecision.java`, `DecisionService.java`, `DecisionServiceTest.java`, `README.md` (PR #63) | in total above | "pick option A. let's do the change for L3" |
| 2026-12-01 | Claude Code | #34 design note and implementation: `POST /clients`, bearer-token filter | `docs/design/0001-client-identity.md`, `auth/`, `model/Client.java`, `dto/`, `store/Client*`, `service/ClientService.java`, `controller/ClientController.java`, tests, `README.md` (PR #64) | in total above | "yes, draft the #34 design note as a file"; "implement this branch and give me the pr" |
| 2026-12-02 | Claude Code | Reviewed Tushar's merge of `main` into the L2 branch; partition docs for Create Analysis and Finalize Decision (#41, part A) | `docs/partitions/api/*.md` (PR #65) | in total above | "check if he did the right job"; "yes, draft PR A for the partition docs" |

## Code marked as AI-generated

Markers are in the PR branches listed; files appear on `main` as each PR merges.

| File | Marker | PR |
| --- | --- | --- |
| `src/test/java/com/strata/service/AnalysisServiceTest.java` | comment above the L1 boundary tests (P1 to P4) | #61 (merged) |
| `src/test/java/com/strata/service/AnalysisServiceTest.java` | comment above the L2 tests (R1 to R5) | #62 |
| `src/test/java/com/strata/service/DecisionServiceTest.java` | comment above the L3 tests (D1 to D6) | #63 |
| `model/Client.java`, `store/ClientStore.java`, `service/ClientService.java`, `dto/RegisterClient*.java` | `AI-generated (Claude Code)` in the class comment | #64 |
| `ClientServiceTest`, `InMemoryClientStoreTest`, `ClientControllerTest`, `TokenAuthFilterTest`, `ClientAuthIntegrationTest` | `AI-generated (Claude Code)` in the class comment | #64 |
| `docs/design/0001-client-identity.md`, `docs/partitions/api/*.md` | drafted by Claude Code, checked by me | #64, #65 |
| `AnalysisService.java`, `DecisionService.java` (iteration 1) | `AI-assisted; see docs/m2-ai-usage.md` | already on `main` |

## What the AI got wrong, and how I caught it

- A first draft of the team table dropped my surname; I corrected it from the project proposal.
- In #34 the new filter broke `ConflictControllerTest` (a Spring test slice); fixed by excluding
  the filter in that test only, since the filter has its own tests.
- Checkstyle rejected test names with two capital letters in a row; renamed twice.
- A partition row claimed a null-description test that did not exist; found by re-reading the
  test helper before opening PR #65.
