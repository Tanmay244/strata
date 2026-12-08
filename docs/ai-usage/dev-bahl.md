# AI usage: Dev Bahl

This file records iteration-2 W5 work and related reviews on 6–7 December 2026
(America/New_York). The original M5 contribution is documented separately in
[`docs/m5-ai-usage.md`](../m5-ai-usage.md); its tool and token figures are not reused here.

## Summary

| Tool | Source / version | Total tokens (input + output) | How measured |
| --- | --- | --- | --- |
| OpenAI Codex agent | Codex desktop/workspace session; exact model/version not independently verified for the full work period | Unavailable for this record | No verified session-total measurement was collected; no estimate or teammate's total substituted |

The rows below describe work, not separate metered sessions. No per-task token totals were
measured, and no cache-read or cached-input totals are claimed. The earlier M5 total belongs
to its own record and is not an iteration-2 measurement.

## Work sessions and contributions

Prompt summaries below are paraphrases of the task instructions, not an invented verbatim
transcript. Dates describe the work period in local time; GitHub may display the following
UTC date for evening activity.

| Date | Purpose | Files or outputs | Tokens | Prompt summary / direction |
| --- | --- | --- | --- | --- |
| 2026-12-06–07 | Fix Compute Consensus behavior for L4, L6 and L13, then document and test its partitions | `ConsensusService.java`, service/controller/API/workflow tests, README and Postman notes ([#74](https://github.com/Tanmay244/strata/pull/74)); `docs/partitions/api/compute-consensus.md`, `docs/partitions/units/ConsensusService.md`, consensus tests ([#83](https://github.com/Tanmay244/strata/pull/83)) | Unavailable | Implement the assigned consensus work using the existing proposal, repository and previous progress; validate the behavior and prepare PRs |
| 2026-12-06–07 | Package the application and check container builds in CI | `Dockerfile`, `.dockerignore`, `.github/workflows/ci.yml` ([#75](https://github.com/Tanmay244/strata/pull/75)) | Unavailable | Complete W5 container packaging and CI verification |
| 2026-12-07 | Add cloud bootstrap, Terraform infrastructure and manual OIDC deployment workflow | `infra/bootstrap/`, `infra/terraform/`, `.github/workflows/deploy.yml`, `docs/deployment/runbook.md` ([#78](https://github.com/Tanmay244/strata/pull/78)) | Unavailable | Prepare deployment through repository-managed infrastructure and short-lived GitHub authentication |
| 2026-12-07 | Finish API/proposal documentation and respond to Shun's review | README changes and review replies ([#77](https://github.com/Tanmay244/strata/pull/77)) | Unavailable | Read the review comments, make the requested changes, request review again, and check approval/CI before merging when authorized |
| 2026-12-07 | Fix the Cloud Run PostgreSQL connection and deployment prerequisites | `pom.xml`, `infra/bootstrap/main.tf`, `infra/terraform/`, mocked Terraform tests, CI/deploy workflows, README and runbook ([#92](https://github.com/Tanmay244/strata/pull/92)) | Unavailable | Fix the repository configuration while project access and OIDC were being prepared; base decisions on the existing code and prior work |
| 2026-12-07 | Review migration and real-database test changes | Review discussion on [#90](https://github.com/Tanmay244/strata/pull/90) and [#95](https://github.com/Tanmay244/strata/pull/95); no authorship claimed for those implementations | Unavailable | Read assigned PRs, inspect actual test results, comment when needed and approve only after verification; merge #95 when explicitly requested |
| 2026-12-07 | Guide infrastructure setup and verify the real deployment | Cloud Shell instructions, read-only resource/log checks, authorized GitHub deployment, private API verification script, sanitized evidence in [#49](https://github.com/Tanmay244/strata/issues/49) | Unavailable | Check that deployment provisioned the intended resources, verify the API and persistence, estimate costs, and record deployment/destroy instructions |
| 2026-12-07 | Review the additional finalization and boundary tests | [#98 review](https://github.com/Tanmay244/strata/pull/98#pullrequestreview-6232752303); no implementation changes | Unavailable | Check the requested review and identify anything that still prevents approval |
| 2026-12-07 | Document repeatable W5 verification and maintain progress context | [W5 test guide](https://github.com/Tanmay244/strata/issues/49#issuecomment-7502026267); local progress context outside the repository | Unavailable | Record the full test procedure, expected outcomes and current progress without publishing credentials |
| 2026-12-07 | Prepare this usage record | `docs/ai-usage/dev-bahl.md` | Unavailable | Read teammates' usage logs and create a comparable record of the work and its evidence |

## Validation and review evidence

- For #92, the agent ran Java 17 `mvn clean verify` after synchronizing the branch with
  main: 352 tests passed with no failures, errors or skips. It also checked Terraform
  formatting/validation and three mocked plan tests, and exercised the packaged application
  against PostgreSQL locally. The [refreshed CI run](https://github.com/Tanmay244/strata/actions/runs/47951437927)
  passed all five checks. Shun reviewed and reapproved the updated head before merge.
- For #95, the agent read the refreshed diff and the actual CI logs rather than relying on
  the green status. [The final reviewed run](https://github.com/Tanmay244/strata/actions/runs/47963113951/job/147130244575)
  reported Testcontainers 1.21.4 and 379 tests with zero skips, including 41 tests across
  five PostgreSQL classes. The [refreshed approval](https://github.com/Tanmay244/strata/pull/95#pullrequestreview-6232727701)
  was pinned to head `e8b8dac`; the agent then performed the user-authorized squash merge.
- Real cloud verification covered Cloud Run readiness/traffic, Cloud SQL, the enabled secret
  version and runtime access, image registry, remote state, PostgreSQL connection and Flyway
  startup. Secret password values were not retrieved.
- The agent created API test records on revision `strata-00001-j8x`, then dispatched the
  normal [GitHub Actions/Terraform deployment](https://github.com/Tanmay244/strata/actions/runs/47961811371).
  GitHub records production approval by `devbahl12`. Terraform changed only Cloud Run
  (0 added, 1 changed, 0 destroyed). After revision `strata-00002-g4n` served all traffic,
  existing tokens, analysis IDs, evidence receipts/timestamps, decisions, conflict results
  and client isolation were verified again. This was an application-revision persistence
  check, not a database restart, load or disaster-recovery test.
- For #98 head `7bb6097`, the agent found that green CI had skipped all 42 PostgreSQL tests,
  including the new concurrency case, because of the old Docker API client. It requested
  that the author incorporate merged #95 and rerun the tests. That review was a request
  for changes, not an approval; later work and the final merge belong to the PR's own record.

## Human involvement and limits of this record

Dev supplied requirements, screenshots and command output, ran the Cloud Shell setup and
infrastructure commands, configured the database user/secret, and gave explicit instructions
for reviews, merges, deployment and issue updates. When the agent proposed a direct Cloud Run
CLI update for the persistence check, Dev required the Terraform deployment chain instead.
The direct update did not execute; the agent confirmed the original revision was unchanged
and subsequently used the normal workflow.

Agent-run tests are identified as such above. This record does not claim that Dev personally
reran every test suite or inspected every generated line. Teammate PR reviews and CI results
provide separate evidence. Secrets and private credential files are excluded from this log.

## AI-assisted scope and source markers

The contribution table identifies the implementation, tests, configuration and documentation
that received AI assistance; review-only work is identified separately. This documentation
change does not add or retrofit source markers in other files.

Existing markers in shared consensus files also describe teammates' contributions, such as
W2 locking, W3 ownership and L9 ordering. They should not be treated as markers for Dev's
entire contribution. The linked PR diffs and earlier M5 record distinguish that work. This
log does not claim that every W5 file already carries an inline AI-generated marker.

## Mistakes, corrections and findings

- Initial bootstrap service-account creation raced IAM API activation. The actual Cloud Shell
  apply exposed the failure. Explicit API dependencies were added in #92; a fresh plan and
  retry completed the remaining resources without discarding the existing state.
- PostgreSQL 16's edition default was incompatible with the chosen small demo tier. #92
  explicitly set Enterprise edition and added a mocked assertion for the configuration.
- The private live-verification script initially omitted required `evidenceType` from a
  disagreement request and expected conflict severity 1.0 instead of 0.8. The agent checked
  `EvidenceService` and `ConflictService`, corrected the script, and reran the checks. These
  were verification-script errors, not application defects.
- The direct-CLI revision proposal would have bypassed the intended deployment process.
  Dev corrected the approach before it changed the service; verification used a real
  Terraform-managed deployment instead.
- Green test jobs were not sufficient evidence of PostgreSQL execution. The #95 review
  verified zero skips, while the later #98 review caught skipped tests on a branch that
  had not yet incorporated the same fix.
- The cost assessment used the actual Cloud Run billing configuration: instance-based
  billing with minimum instances zero. It did not assume that scale-to-zero meant
  request-based billing or that education credits guaranteed a zero bill.

## External dependencies and sources

The deployment work uses existing Spring Boot/JDBC dependencies, the Cloud SQL Java Connector
added through Maven, Terraform providers and GitHub Actions referenced by the repository.
Google Cloud and HashiCorp documentation informed configuration and operating instructions.
No third-party implementation source was intentionally vendored in these W5 changes; package
dependencies and external instructions should not be confused with original project code.
