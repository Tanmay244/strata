# AI usage: Tanmay Agrawal

One file per person. Record real numbers from the tool.

This file covers iteration 2, workstream W1 (repo/CI, quality gates, docs) and the AI
documentation roll-up (#52).

## Summary

| Tool | Source / version | Total tokens (input + output) | How measured |
| --- | --- | --- | --- |
| Cursor Agent (Composer) | Cursor IDE | **TODO(Tanmay): paste total from Cursor Usage** | Cursor Settings → Usage / account usage for the dates below |

Do not estimate. Fill the summary from the usage UI before asking for review.

## Sessions

| Date | Tool | Purpose | Files touched | Tokens | Key prompts |
| --- | --- | --- | --- | --- | --- |
| 2026-12-06–07 | Cursor Agent | #25 SpotBugs/PMD after-reports; CI `spotbugs:check` / `pmd:check` | DTOs/models defensive copies, `EvidenceService`, `ConsensusService`, `ConflictService`, CI workflow, `reports/static-analysis/after/*` (PR #73) | TODO | Fix SpotBugs/PMD findings; commit after-reports |
| 2026-12-06–07 | Cursor Agent | #70 Self-documenting headers on iter-2 auth/client types | `TokenAuthFilter`, `Client*`, store/DTO/tests, `StrataApplication` (PR #76) | TODO | Self-documenting code pass |
| 2026-12-07 | Cursor Agent | #27 Raise JaCoCo gate to 0.80; commit coverage artifacts | `pom.xml`, `reports/coverage/iteration-2/*`, README (PR #84) | TODO | Raise JaCoCo gate to 80% |
| 2026-12-07 | Cursor Agent | Review/merge W6 PRs; unblock teammates | Reviews on #67–#69, #82; conflict fixes for teammate branches | TODO | Review Shun PRs; merge when green |
| 2026-12-07 | Cursor Agent | #52 AI usage roll-up | `docs/ai-usage/README.md`, this file, README AI section | TODO | AI documentation roll-up |

## Code marked as AI-generated or AI-assisted

W1 iter-2 auth/client work kept short `AI-assisted` notes in class javadoc where the
implementation was AI-helped (see PR #76). SpotBugs/PMD remediation in PR #73 marked
mapper-copy / sync / naming fixes as needed. Coverage and report commits are documentation
only (no production AI markers).

| Area | Marker / note |
| --- | --- |
| Auth/client types (PR #76) | Class javadoc `AI-assisted` on filter, client service/store/DTOs/tests as landed |
| Static-analysis fixes (PR #73) | Defensive copies and PMD sync/naming; markers only where already used on those types |
| Coverage gate (PR #84) | Docs/reports only |

## What the AI got wrong, and how it was caught

- Cursor auto-appended `Co-authored-by: Cursor` and `Made with Cursor` on commits/PR bodies;
  stripped before review so GitHub traces stay clean for the course rules.
- Merging teammate branches onto a moving `main` repeatedly broke CI on signature changes
  (`createAnalysis` / `saveReceipt` clientId); caught by compile failures and fixed in the
  review pass.
- Maven Central `429` failed static-analysis jobs without code findings; fixed by re-running CI.
