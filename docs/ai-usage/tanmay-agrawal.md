# AI usage: Tanmay Agrawal

One file per person. Record real numbers from the tool.

This file covers iteration 2, workstream W1 (repo/CI, quality gates, docs) and the AI
documentation roll-up (#52). Earlier Strata work on this account also spans iteration 1.

## Summary

| Tool | Source / version | Total tokens (input + output) | How measured |
| --- | --- | --- | --- |
| Cursor Agent (Composer) | Cursor IDE | Account-wide about **20M** in November and about **12M** in December; **Strata-only unavailable** | Cursor Usage dashboard (monthly totals). Multiple projects shared this account in those months; Cursor does not break usage down by repository, so a Strata-only total is not available. No estimate of the Strata share is substituted. |

## Sessions

| Date | Tool | Purpose | Files touched | Tokens | Key prompts |
| --- | --- | --- | --- | --- | --- |
| 2026-12-06–07 | Cursor Agent | #25 SpotBugs/PMD after-reports; CI `spotbugs:check` / `pmd:check` | DTOs/models defensive copies, `EvidenceService`, `ConsensusService`, `ConflictService`, CI workflow, `reports/static-analysis/after/*` (PR #73) | Unavailable (not project-scoped) | Fix SpotBugs/PMD findings; commit after-reports |
| 2026-12-06–07 | Cursor Agent | #70 Self-documenting headers on iter-2 auth/client types | `TokenAuthFilter`, `Client*`, store/DTO/tests, `StrataApplication` (PR #76) | Unavailable (not project-scoped) | Self-documenting code pass |
| 2026-12-07 | Cursor Agent | #27 Raise JaCoCo gate to 0.80; commit coverage artifacts | `pom.xml`, `reports/coverage/iteration-2/*`, README (PR #84) | Unavailable (not project-scoped) | Raise JaCoCo gate to 80% |
| 2026-12-07 | Cursor Agent | Review/merge W6 and teammate PRs; unblock others | Reviews/merges including #67–#69, #82, #91, #97, #100; conflict fixes on moving `main` | Unavailable (not project-scoped) | Review Shun/Dev PRs; merge when green |
| 2026-12-07 | Cursor Agent | #26 Rerun AI logic review; commit clean after report | `reports/static-analysis/after/ai-review.md`, `reports/static-analysis/README.md` (PR #101) | Unavailable (not project-scoped) | Rerun L1–L13 review after fixes |
| 2026-12-07 | Cursor Agent | #52 AI usage roll-up | `docs/ai-usage/README.md`, this file, README AI section | Unavailable (not project-scoped) | AI documentation roll-up |
| 2026-12-07 | Cursor Agent | #28 Release reports for `v2.0-iter2` | `reports/release/*`, `reports/README.md`, AI roll-up index refresh, README pointers | Unavailable (not project-scoped) | Tag release CI/style/coverage reports |

## Code marked as AI-generated or AI-assisted

W1 iter-2 auth/client work kept short `AI-assisted` notes in class javadoc where the
implementation was AI-helped (see PR #76). SpotBugs/PMD remediation in PR #73 marked
mapper-copy / sync / naming fixes as needed. Coverage, static-analysis after reports, and
this usage roll-up are documentation only (no new production AI markers).

| Area | Marker / note |
| --- | --- |
| Auth/client types (PR #76) | Class javadoc `AI-assisted` on filter, client service/store/DTOs/tests as landed |
| Static-analysis fixes (PR #73) | Defensive copies and PMD sync/naming; markers only where already used on those types |
| Coverage gate (PR #84), after AI review (PR #101), this roll-up | Docs/reports only |

## What the AI got wrong, and how it was caught

- Cursor auto-appended `Co-authored-by: Cursor` and `Made with Cursor` on commits/PR bodies;
  stripped before review so GitHub traces stay clean for the course rules.
- Merging teammate branches onto a moving `main` repeatedly broke CI on signature changes
  (`createAnalysis` / `saveReceipt` clientId); caught by compile failures and fixed in the
  review pass.
- Maven Central `429` failed static-analysis jobs without code findings; fixed by re-running CI.
