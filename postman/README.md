# Strata Postman collection

Import `Strata.postman_collection.json` and `Local.postman_environment.json` into a workspace
named **Strata**, then select the **Strata - local** environment. This repository supplies
the importable workspace assets; it does not create a hosted Postman workspace.

## Automated HTTP boundary tests

`mvn -Dtest=ApiBoundaryTest test` runs the current API against an embedded server on a random
port with the in-memory store. `mvn verify` runs the same suite in CI. Workflow cases register
their own client via HTTP, send its bearer token on protected calls, and use fresh request IDs.

| Operation | IDs | Boundary cases and expected behavior |
| --- | --- | --- |
| Register Client | R1–R5 | Missing, empty, blank, or 101-character names return 400. Names of length 1, 99, and 100 return 201 with an ID, token, normalized name, and timestamp. Padding is stripped before checking the limit. |
| Bearer authentication | H1–H4 | Missing, malformed, and unknown credentials return 401 with `WWW-Authenticate: Bearer` and a JSON error. Two registrations with the same display name get different IDs and tokens, and each token can create an analysis. |
| Create Analysis | A1–A4 | Omitted defaults to 1. Count 0 returns 400 and can be corrected using the same request ID. Counts 1 and 2 return 201. |
| Submit Evidence | E1–E5 | Scores -0.01 and 1.01 return 400. Scores 0, 0.01, 0.99, and 1 return 200 with the same normalized score. A rejected score leaves the analysis without accepted evidence and the request ID available. Replays return the same receipt. |
| Detect Conflicts | F1–F5 | For opposing evidence with severity 0.5, thresholds 0, 0.49, and 0.5 return one pair. Omission, 0.51, and 1 return no pairs. Empty, NaN, -0.01, and 1.01 return 400. |
| Compute Consensus | C1–C3 | With a minimum of two, one accepted record returns 409. Adding the second allows a retry. Two and three records return 200 and the correct evidence count. |
| Finalize Decision | D1–D5 | For consensus confidence 0.5625, omission, 0, 0.5624, and 0.5625 allow finalization. 0.5626 and 1 return 422, and -0.01 and 1.01 return 400. Failed requests can be corrected using the same ID. |

Cross-client request ID and record isolation tests depend on #35. Tests for persisted data
depend on the PostgreSQL store and migrations in #29 and #30.

## Five-operation end-to-end workflow

All five operations are implemented. The numbered folders run in sequence:

```
01 - Create Analysis  →  02 - Submit Evidence (×2)  →  03 - Detect Conflicts
  →  04 - Compute Consensus  →  05 - Finalize Decision
```

Start the service:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
mvn spring-boot:run
```

Run the full collection with Newman:

```bash
npx --yes newman@6.2.1 run postman/Strata.postman_collection.json \
  -e postman/Local.postman_environment.json \
  --folder "01 - Create Analysis (M2)" \
  --folder "02 - Submit Evidence (M3)" \
  --folder "03 - Detect Conflicts (M4)" \
  --folder "04 - Compute Consensus (M5)" \
  --folder "05 - Finalize Decision (M2)"
```

Or open Postman, run the five numbered folders in order (exclude **M4 isolated tests**).
The first request in folder 01 generates a fresh `runId` so repeated runs do not collide.
`analysisId` and `consensusResultId` are captured automatically between steps.

## M4 isolated tests

To exercise Detect Conflicts against controlled fixture data, start the fixture server:

```bash
mvn spring-boot:test-run -Dspring-boot.run.main-class=com.strata.ConflictApiTestApplication
```

In PowerShell, quote the property argument:

```powershell
mvn spring-boot:test-run '-Dspring-boot.run.main-class=com.strata.ConflictApiTestApplication'
```

The launcher uses `127.0.0.1:8081`. It loads fixed records through the in-memory store and
does not add production seeding/reset endpoints. Test sources and fixtures are excluded from
`mvn package` output. Stop the launcher with Ctrl+C after testing.

Select **M4 isolated tests**, nested under **03 - Detect Conflicts (M4)**, and run the
whole folder in order. Its 20 requests assert the exact report, default/explicit thresholds,
inclusive boundaries, no-conflict results, READY/FINALIZED reads, invalid thresholds,
missing analyses, insufficient accepted evidence, and repeatability after failed requests.

For a command-line run:

```bash
npx --yes newman@6.2.1 run postman/Strata.postman_collection.json \
  -e postman/Local.postman_environment.json --folder "M4 isolated tests"
```

| Fixture ID | Data |
|---|---|
| `m4-conflicts` | APPROVE/.9, REJECT/.7, approve/.9 from three sources, plus rejected DEFER |
| `m4-empty` | No evidence |
| `m4-single` | One accepted and one rejected record |
| `m4-compatible` | READY; equivalent claims, equal confidence |
| `m4-finalized` | FINALIZED; opposing claims with confidence 1 |
| `m4-missing` | Intentionally absent |

`fixtureBaseUrl` controls these requests; `baseUrl` controls the normal workflow. They
default to `http://127.0.0.1:8081` and `http://localhost:8080` respectively. Fixtures are
in-memory and reset when the test server restarts.

## M3 dedicated collection

`m3-submit-evidence.postman_collection.json` contains 28 requests for Submit Evidence only.
It uses the M3 fixture launcher (see main README for instructions).

## Collection variables

| Variable | Default | Set by |
|---|---|---|
| `baseUrl` | `http://localhost:8080` | environment file |
| `fixtureBaseUrl` | `http://127.0.0.1:8081` | environment file |
| `runId` | (generated) | prerequest script in folder 01 |
| `analysisId` | (captured) | test script in folder 01 |
| `consensusResultId` | (captured) | test script in folder 04 |
