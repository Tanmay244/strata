# AI usage for Shun Yan

## Iteration 2

**Tool** OpenAI Codex desktop agent, December 3–7, 2026.

| Input tokens | Cached input (included in input) | Output tokens | Total tokens |
| ---: | ---: | ---: | ---: |
| 153,765,111 | 148,600,832 | 206,712 | 153,971,823 |

Measured from the change in Codex’s cumulative `token_count` records between the first
Iteration 2 planning turn and the start of this log. The same chat covered planning, coding,
verification, and PR review. The tool reports a combined total for this window.

## Work and steering

| Work | My steering |
| --- | --- |
| #55 and #60 — Partition template, Submit Evidence limits, and tests | Do #55 and #60 first. Keep the work local until I say to push. |
| #56 and #57 — HTTP boundaries, client isolation, restart persistence, class tests, and workflow tests | Do the independent parts first. Finish coverage that needs client scoping or PostgreSQL after those changes land. State dependencies in review requests. |
| #58, #59, and #72 — Both-store run, branch coverage, and API test reporting in CI | Start what can run now. Use Java 17, keep the quality gates, and record the verification results. |
| PR follow-ups and reviews | Use my Chrome when needed. Request the assigned reviewer, wait for green CI, and leave my PR merges to a teammate. |

## AI-assisted code and tests

- `EvidenceService`, `EvidenceServiceTest`, and `EvidenceControllerTest` (Submit Evidence limits).
- `InMemoryStoreTest` and `AnalysisWorkflowIntegrationTest` (class and workflow tests).
- `ApiBoundaryTest`, `ClientScopingApiTest`, and `ApiPostgresRestartTest` (HTTP coverage).
- The API test report check in `.github/workflows/ci.yml`, partition docs, and test reports.
