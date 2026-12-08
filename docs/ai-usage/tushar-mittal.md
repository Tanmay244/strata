# AI usage: Tushar Mittal

One file per person. Record real numbers from the tool.

This file covers iteration 2, workstream W2 (persistence, issues #29 to #33).

## Summary

| Tool | Source / version | Total tokens (input + output) | How measured |
| --- | --- | --- | --- |
| Claude Code (desktop app) | `claude-opus-5-5` | 70,818,364 (517,324 new input + 70,103,469 cached input + 197,571 output) | Summed from the `usage` fields in the Claude Code session log, one count per API response |

Almost all of the input total is cached context: the conversation is re-read on every call and
billed as cache reads. The W2 work ran in one session, so the counts are split by phase, not by
issue. Review of Dev's #92 in the same session (984,412 tokens) is W5 work and is not counted here.

Human review: every W2 PR was reviewed and approved by another team member before it merged.
Siri Du approved and merged #85, #87, #88 and #89. Dev Bahl reviewed #90 (the re-land of #86)
and his comment that idempotency receipts were not yet persisted was fixed before approval.

## Sessions

| Date | Tool | Purpose | Files touched | Tokens | Key prompts |
| --- | --- | --- | --- | --- | --- |
| 2026-12-07 | Claude Code | Implement #29 to #33 and open the five stacked PRs (#85 to #89): `StrataStore` and Postgres stores (#29), Flyway migration and docker-compose (#30), receipts in the store with analysis locking, L5 and L11 (#31), real-Postgres tests (#32), partition docs and unit tests (#33) | `store/*`, `common/Timestamps.java`, `common/ReceiptTakenException.java`, services, `StrataApplication.java`, `application*.properties`, `pom.xml`, `db/migration/V1__create_tables.sql`, `docker-compose.yml`, `README.md`, tests, `docs/testing/external-integration.md`, `docs/partitions/units/*.md` | 50,776,152 (219,959 new input, 50,398,771 cached, 157,422 output) | "Lets start each one and post PRs for each" (with the W2 plan for #29 to #33) |
| 2026-12-07 | Claude Code | Keep the stack mergeable: SpotBugs and PMD fixes after #73, rebases onto main, README conflicts on #90, #87, #88, Dev's review comment on #90, CI reruns after Maven Central rate limits | same files, mostly `README.md` | 19,300,370 (147,515 new input, 19,115,854 cached, 37,001 output) | "can you update all the branches", "just push it", "its merged, rebase and merge #87 now" |
| 2026-12-07 | Claude Code | Fill in this log | `docs/ai-usage/tushar-mittal.md` | 741,842 (149,850 new input, 588,844 cached, 3,148 output), counted up to this edit | "i still have to do the ai thing" |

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
