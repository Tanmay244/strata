# Review-panel end-to-end checklist

Run from the repository root with Node.js 22 or newer and a running Strata service. For a local
service, use `mvn spring-boot:run` on Java 17 in a separate terminal. The example commands use
`http://localhost:8080`. To check a deployed service, use its HTTPS base URL in both commands.

Use a shell with `STRATA_TOKEN` unset so this check exercises registration and profile reuse.
For each checklist run, choose a fresh profile filename outside the repository and use it in
both commands.

## Input

- Client name `panel-e2e`
- The checked-in [review fixture](examples/reviews.json), topic `Should we release the feature?`
  and evidence type `software-review` for both reviewers

| Reviewer | Claim | Confidence |
| --- | --- | --- |
| `reviewer-a` | `APPROVE` | `0.9` |
| `reviewer-b` | `REQUEST_CHANGES` | `0.7` |

## Run and check

```sh
node client/strata.mjs register panel-e2e --base-url http://localhost:8080 --profile ../strata-e2e-01.json
node client/strata.mjs run client/examples/reviews.json --base-url http://localhost:8080 --profile ../strata-e2e-01.json
```

Both commands should exit with code `0`. IDs in angle brackets are assigned at runtime. For the
conflict, either reviewer may appear first as long as the claim stays with its source.

| API call | What to verify in the CLI output |
| --- | --- |
| `POST /clients` | `Registered <clientId>. Profile saved to …` and the profile file exists |
| `POST /analyses` | A `Request ID: <requestId>` line and an `Analysis: <analysisId>` line |
| `POST /analyses/{analysisId}/evidence` | `reviewer-a: ACCEPTED (<evidenceId>)` and `reviewer-b: ACCEPTED (<evidenceId>)` with distinct evidence IDs |
| `GET /analyses/{analysisId}/conflicts` | `Conflicts: 1`, with `reviewer-a (APPROVE)` and `reviewer-b (REQUEST_CHANGES)` in the same pair at `severity 0.8` |
| `POST /analyses/{analysisId}/consensus` | `Consensus: APPROVE (<consensusResultId>), confidence <score>`, with a score in `[0, 1]` |
| `POST /analyses/{analysisId}/decision` | `Decision: APPROVE (<decisionId>), FINALIZED` |

Rerun both commands with a fresh profile filename. Expect the same outcome for the same fixture,
with a different client ID and new request, analysis, evidence, consensus, and decision IDs on the
same running service.
