# AI usage: Dev Bahl

I used Codex for my iteration-2 W5 work and related reviews on 6–7 December 2026
(America/New_York). My earlier M5 work is documented in
[`docs/m5-ai-usage.md`](../m5-ai-usage.md).

## Summary

| Tool | Recorded model / version | Total tokens (input + output) | How measured |
| --- | --- | ---: | --- |
| OpenAI Codex | `gpt-6-astra`; client `0.166.0` | 51,103,631 | Cumulative `total_token_usage` in this conversation's local Codex session log |

| Recorded counter | Tokens |
| --- | ---: |
| Input | 50,991,910 |
| Cached input (included in input) | 50,391,552 |
| Output | 111,721 |
| **Total: input + output** | **51,103,631** |

Session started 7 December 2026 at 14:37 EST. Measurement checkpoint:
7 December 2026 at 21:01:29 EST (`2026-12-08T02:01:29.320Z`). Counts come from the
`token_count` event's cumulative `total_token_usage` object in the local
`~/.codex/sessions/2026/12/07/rollout-*.jsonl` log, matched to this conversation.
Cached input is already part of input and is not added again. These are session totals,
not separate totals for each task below; work before this session is outside this measurement.

## Work sessions and contributions

The last column summarizes what I asked Codex to do. Dates use my local timezone
(America/New_York).

| Date | Purpose | Files or outputs | Prompt summary / direction |
| --- | --- | --- | --- |
| 2026-12-06–07 | Fix Compute Consensus behavior for L4, L6 and L13, then document and test its partitions | `ConsensusService.java`, service/controller/API/workflow tests, README and Postman notes ([#74](https://github.com/Tanmay244/strata/pull/74)); `docs/partitions/api/compute-consensus.md`, `docs/partitions/units/ConsensusService.md`, consensus tests ([#83](https://github.com/Tanmay244/strata/pull/83)) | Implement the assigned consensus work using the existing proposal, repository and previous progress; validate the behavior and prepare PRs |
| 2026-12-06–07 | Package the application and check container builds in CI | `Dockerfile`, `.dockerignore`, `.github/workflows/ci.yml` ([#75](https://github.com/Tanmay244/strata/pull/75)) | Complete W5 container packaging and CI verification |
| 2026-12-07 | Add cloud bootstrap, Terraform infrastructure and manual OIDC deployment workflow | `infra/bootstrap/`, `infra/terraform/`, `.github/workflows/deploy.yml`, `docs/deployment/runbook.md` ([#78](https://github.com/Tanmay244/strata/pull/78)) | Prepare deployment through repository-managed infrastructure and short-lived GitHub authentication |
| 2026-12-07 | Finish API/proposal documentation and respond to Shun's review | README changes and review replies ([#77](https://github.com/Tanmay244/strata/pull/77)) | Read the review comments, make the requested changes, request review again, and check approval/CI before merging when authorized |
| 2026-12-07 | Fix the Cloud Run PostgreSQL connection and deployment prerequisites | `pom.xml`, `infra/bootstrap/main.tf`, `infra/terraform/`, mocked Terraform tests, CI/deploy workflows, README and runbook ([#92](https://github.com/Tanmay244/strata/pull/92)) | Fix the repository configuration while project access and OIDC were being prepared; base decisions on the existing code and prior work |
| 2026-12-07 | Review migration and real-database test changes | Review discussion on [#90](https://github.com/Tanmay244/strata/pull/90) and [#95](https://github.com/Tanmay244/strata/pull/95); no authorship claimed for those implementations | Read assigned PRs, inspect actual test results, comment when needed and approve only after verification; merge #95 when explicitly requested |
| 2026-12-07 | Guide infrastructure setup and verify the real deployment | Cloud Shell instructions, read-only resource/log checks, authorized GitHub deployment, private API verification script, sanitized evidence in [#49](https://github.com/Tanmay244/strata/issues/49) | Check that deployment provisioned the intended resources, verify the API and persistence, estimate costs, and record deployment/destroy instructions |
| 2026-12-07 | Review the additional finalization and boundary tests | [#98 review](https://github.com/Tanmay244/strata/pull/98#pullrequestreview-6232752303); no implementation changes | Check the requested review and identify anything that still prevents approval |
| 2026-12-07 | Document repeatable W5 verification and maintain progress context | [W5 test guide](https://github.com/Tanmay244/strata/issues/49#issuecomment-7502026267); local progress context outside the repository | Record the full test procedure, expected outcomes and current progress without publishing credentials |
| 2026-12-07 | Prepare this usage record | `docs/ai-usage/dev-bahl.md` | Read teammates' usage logs and create a comparable record of the work and its evidence |

## Validation and review evidence

- For #92, I had Codex run Java 17 `mvn clean verify` after synchronizing the branch with
  main: 352 tests passed with no failures, errors or skips. Codex also checked Terraform
  formatting/validation and three mocked plan tests, and exercised the packaged application
  against PostgreSQL locally. The [refreshed CI run](https://github.com/Tanmay244/strata/actions/runs/47951437927)
  passed all five checks. Shun reviewed and reapproved the updated head before merge.
- For #95, I had Codex read the refreshed diff and the actual CI logs rather than relying on
  the green status. [The final reviewed run](https://github.com/Tanmay244/strata/actions/runs/47963113951/job/147130244575)
  reported Testcontainers 1.21.4 and 379 tests with zero skips, including 41 tests across
  five PostgreSQL classes. The [refreshed approval](https://github.com/Tanmay244/strata/pull/95#pullrequestreview-6232727701)
  was pinned to head `e8b8dac`; I then asked Codex to perform the squash merge.
- I used Codex to verify Cloud Run readiness/traffic, Cloud SQL, the enabled secret
  version and runtime access, image registry, remote state, PostgreSQL connection and Flyway
  startup. Secret password values were not retrieved.
- I had Codex create API test records on revision `strata-00001-j8x`, then run the
  normal [GitHub Actions/Terraform deployment](https://github.com/Tanmay244/strata/actions/runs/47961811371).
  GitHub records production approval by `devbahl12`. Terraform changed only Cloud Run
  (0 added, 1 changed, 0 destroyed). After revision `strata-00002-g4n` served all traffic,
  existing tokens, analysis IDs, evidence receipts/timestamps, decisions, conflict results
  and client isolation were verified again. This was an application-revision persistence
  check, not a database restart, load or disaster-recovery test.
- While reviewing #98 head `7bb6097` with Codex, I found that green CI had skipped all 42 PostgreSQL tests,
  including the new concurrency case, because of the old Docker API client. I requested
  that the author incorporate merged #95 and rerun the tests. That review was a request
  for changes, not an approval; later work and the final merge belong to the PR's own record.

## How I worked with Codex

I supplied requirements, screenshots and command output, ran the Cloud Shell setup and
infrastructure commands, and configured the database user and secret. I asked Codex to
inspect the repository and previous progress before making changes, check review comments
and CI, and carry out the reviews, merges and deployment actions I requested.

When Codex proposed a direct Cloud Run CLI update for the persistence check, I asked it to
use Terraform and the proper deployment chain. The direct update did not execute. Codex
confirmed the original revision was unchanged and used the GitHub workflow instead.

## AI-assisted source

I used Codex on the code, tests, configuration and documentation listed in the contribution
table. The PR links identify my changes separately from the teammate PRs I reviewed.
My earlier M5 source is listed in its own record. Existing comments in the shared consensus
files also identify teammates' W2 locking, W3 ownership and L9 ordering changes.

## Mistakes, corrections and findings

- Initial bootstrap service-account creation raced IAM API activation. The actual Cloud Shell
  apply exposed the failure. Explicit API dependencies were added in #92; a fresh plan and
  retry completed the remaining resources without discarding the existing state.
- PostgreSQL 16's edition default was incompatible with the chosen small demo tier. #92
  explicitly set Enterprise edition and added a mocked assertion for the configuration.
- The private live-verification script initially omitted required `evidenceType` from a
  disagreement request and expected conflict severity 1.0 instead of 0.8. I had Codex check
  `EvidenceService` and `ConflictService`, correct the script, and rerun the checks. These
  were verification-script errors, not application defects.
- The direct-CLI revision proposal would have bypassed the intended deployment process.
  I corrected the approach before it changed the service; verification used a real
  Terraform-managed deployment instead.
- Green test jobs were not sufficient evidence of PostgreSQL execution. The #95 review
  verified zero skips, while the later #98 review caught skipped tests on a branch that
  had not yet incorporated the same fix.
- The cost assessment used the actual Cloud Run billing configuration: instance-based
  billing with minimum instances zero. It did not assume that scale-to-zero meant
  request-based billing or that education credits guaranteed a zero bill.

## External dependencies and sources

For deployment, I used existing Spring Boot/JDBC dependencies, the Cloud SQL Java Connector
added through Maven, Terraform providers and GitHub Actions referenced by the repository.
Google Cloud and HashiCorp documentation informed configuration and operating instructions.
I added package dependencies rather than copying third-party implementation source into the project.
