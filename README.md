# Strata

Spring Boot service that collects evidence for an analysis, detects conflicts, computes a
consensus, and records a final decision. The default configuration holds data in memory.

For the hosted service, see [Cloud deployment](#cloud-deployment), the
[step-by-step live API testing guide](docs/deployment/live-api-testing.md), and the
[deployment runbook](docs/deployment/runbook.md). The service URL is an API endpoint, not a browser UI.

## Style checker

- **Tool:** [Checkstyle](https://checkstyle.org/) via `maven-checkstyle-plugin`
- **Ruleset:** `google_checks.xml` (Google Java Style), bundled with Checkstyle 10.17.0
- Runs automatically in the `validate` phase and **fails the build on any warning**.
  Run it alone with `mvn checkstyle:check`.
- Iteration-2 release report (clean): [`reports/release/checkstyle-result.xml`](reports/release/checkstyle-result.xml)
  with the matching CI and JaCoCo evidence under [`reports/release/`](reports/release/SUMMARY.md).
  The planned second-iteration tag is **`v2.0-iter2`** (create/push after the release-report PR merges).

## Build, run, test

Requires Java 17 and Maven 3.9+. Confirm `java -version` and `mvn -version` use Java 17.
On macOS, select it with `export JAVA_HOME=$(/usr/libexec/java_home -v 17)`.

```bash
mvn clean verify          # style check + compile + tests + coverage check
mvn spring-boot:run       # starts on http://localhost:8080
mvn test                 # all JUnit tests
mvn -Dtest=EvidenceServiceTest,EvidenceControllerTest test  # M3 tests only
java -jar target/strata-0.0.1-SNAPSHOT.jar  # after clean verify
```

### Run with Docker

Build and run the service locally. The image is built from source with Java 17 and runs as a
non-root user; it does not contain credentials or require build secrets.

```bash
docker build -t strata:local .
docker run --rm -p 8080:8080 strata:local
```

The service is available at `http://localhost:8080`. With the default configuration, data is held
in memory and is cleared when the container stops.

### Run with Postgres

By default the service keeps everything in memory. The `postgres` profile stores clients,
analyses, evidence, consensus results, decisions and idempotency receipts in Postgres instead,
so retries with the same `requestId` still replay after a restart. Flyway creates the tables on
startup from `src/main/resources/db/migration/`.

```bash
docker compose up --build        # Postgres 16 + the service on http://localhost:8080
```

To use your own database, set the connection and activate the profile:

```bash
export SPRING_PROFILES_ACTIVE=postgres
export STRATA_DB_URL=jdbc:postgresql://localhost:5432/strata   # default
export STRATA_DB_USER=strata                                   # default
export STRATA_DB_PASSWORD=...                                  # required, no default
mvn spring-boot:run
```

| Setting | Where | Default |
|---|---|---|
| `strata.store` | `application.properties`, set to `postgres` by the profile | `memory` |
| `STRATA_DB_URL` | environment | `jdbc:postgresql://localhost:5432/strata` |
| `STRATA_DB_USER` | environment | `strata` |
| `STRATA_DB_PASSWORD` | environment | none, required |

After `mvn clean verify`:
- **JaCoCo branch coverage report:** `target/site/jacoco/index.html`
  (release baseline: **91.35% branch**, 243/266 — minimum enforced is 80%; see
  [`reports/release/`](reports/release/SUMMARY.md))
- **Checkstyle report:** `target/checkstyle-result.xml`
  (build fails on any violation; must be clean to proceed; release copy in
  [`reports/release/checkstyle-result.xml`](reports/release/checkstyle-result.xml))

### CI

The GitHub Actions workflow runs for pull requests targeting `main`, pushes to `main`, and `v*`
tags. It has five checks:

- **Style (Checkstyle, Google Java Style)** runs `mvn -B -ntp checkstyle:check`.
- **Static analysis (SpotBugs + find-sec-bugs, PMD)** runs
  `mvn -B -ntp -DskipTests compile spotbugs:check pmd:check`.
- **Unit, class, integration and API tests + coverage** runs `mvn -B -ntp verify`.
- **Infrastructure (Terraform format and validate)** checks formatting, validates both Terraform roots,
  and runs mocked Cloud Run configuration tests.
- **Container image build** builds the image without publishing.

The test job also runs the client CLI tests with `node --test client/strata.test.mjs`.
The API boundary suite runs against a local HTTP server in the same job. Its Surefire report
is included in the `test-and-coverage-reports` artifact.
To run the checks locally, use the commands above, then:

```bash
mvn -B -ntp -DskipTests compile spotbugs:check pmd:check
node --test client/strata.test.mjs
terraform fmt -check -recursive infra
terraform -chdir=infra/bootstrap init -backend=false -input=false
terraform -chdir=infra/bootstrap validate
terraform -chdir=infra/terraform init -backend=false -input=false
terraform -chdir=infra/terraform validate
docker build -t strata:local .
```

## Project layout

```
src/main/java/com/strata/
  controller/  one REST controller per operation
  service/     one service per operation, holds the business logic
  dto/         request and response bodies per operation
  model/       Analysis, Evidence, ConsensusResult, FinalDecision and status enums
  store/       store interfaces, default in-memory stores and PostgreSQL JDBC implementations
  auth/        bearer-token authentication filter
  common/      GlobalExceptionHandler, custom HTTP exceptions, Timestamps
```

Configuration locations:

- `src/main/resources/application.properties`: application configuration (default port: 8080).
  Override the port with `SERVER_PORT=8081 mvn spring-boot:run`.
- `src/main/resources/application-postgres.properties`: the `postgres` profile (database
  connection from the environment).
- `src/main/resources/db/migration/`: Flyway migrations for the Postgres schema.
- `docker-compose.yml`: local Postgres plus the service on the `postgres` profile.
- `pom.xml`: dependencies, Java version, test runner, and Checkstyle plugin configuration.
- `google_checks.xml`: bundled in the Checkstyle dependency; there is no local ruleset file.
- `postman/m3-submit-evidence.postman_collection.json`: M3 API tests and local URL/analysis variables.

With the default profile the service stores data and idempotency receipts in memory; restarting
clears both. With the `postgres` profile, both survive restarts (see "Run with Postgres").

## Endpoints

All five analysis operations are implemented: M2 (Create Analysis and Finalize Decision), M3
(Submit Evidence), M4 (Detect Conflicts), and M5 (Compute Consensus). Client registration is also
available.

| Operation | Method and path | Request | Success response | Application error statuses |
|---|---|---|---|---|
| Register client | `POST /clients` | JSON: required `name` (nonblank; at most 100 characters after trimming) | `201`; `clientId`, `name`, one-time `token`, `createdAt` | `400` invalid or missing body/name |
| Create analysis | `POST /analyses` | JSON: required `requestId`, `topic`; optional `description`, `minimumEvidenceCount` (default `1`, minimum `1`) | `201` new analysis or `200` replay; `analysisId`, `status`, `createdAt`, `minimumEvidenceCount` | `400` invalid or missing fields, `409` same `requestId` with different fields |
| Submit evidence | `POST /analyses/{analysisId}/evidence` | JSON: required `requestId`, `sourceId`, `claim`, `confidenceScore`, `evidenceType`; optional object `metadata` | `200`; `evidenceId`, `normalizedConfidenceScore`, `submittedAt`, `acceptanceStatus` | `400` invalid input, `404` unknown analysis or one owned by another client, `409` closed analysis, conflicting retry or duplicate |
| Detect conflicts | `GET /analyses/{analysisId}/conflicts` | Optional query `conflictThreshold` (default `0.6`, plain decimal in `[0, 1]`) | `200`; `conflictingSourcePairs`, `conflictSeverityScores`, `conflictingClaims` | `400` invalid threshold, `404` unknown analysis or one owned by another client, `409` fewer than two accepted evidence records |
| Compute consensus | `POST /analyses/{analysisId}/consensus` | No body | `200`; `consensusResultId`, `consensusClaim`, `consensusConfidenceScore`, `evidenceCount` | `400` invalid analysis ID, `404` unknown analysis or one owned by another client, `409` insufficient evidence, finalized analysis, invalid stored evidence or all accepted evidence having confidence `0` |
| Finalize decision | `POST /analyses/{analysisId}/decision` | JSON: required `requestId`, `consensusResultId`; optional `minimumConfidenceThreshold` in `[0, 1]` | `200`; `decisionId`, `finalDecision`, `confidenceScore`, `analysisStatus`, `supportingEvidenceIds` | `400` invalid input, `404` unknown analysis or one owned by another client, `409` already finalized or replay does not match, `422` missing/mismatched consensus or confidence below threshold |

Every endpoint except `POST /clients` requires `Authorization: Bearer <token>`. Authentication
runs before request validation. Missing, malformed or unknown tokens return `401` with
`{"error":"Missing or invalid token"}` and `WWW-Authenticate: Bearer`.

**Error format.** Every error from every endpoint has the same body and content type
`application/json`:

```json
{"error": "Analysis does not exist"}
```

`error` is a short human-readable message; the HTTP status code carries the machine-readable
class of the error. This holds for our own validation, ownership and state errors (`400`, `404`,
`409`, `422`), for the token check (`401`), and for errors raised before a controller runs:
malformed JSON (`400`), a wrong method (`405`, with the `Allow` header), a wrong media type
(`415`), an unknown path (`404`) and unexpected failures (`500`, with the fixed message
`Internal server error`; details are only in the server log). Clients should branch on the status
code and show or log `error`; the exact text of a message may change. Partitions and tests:
`docs/partitions/api/error-responses.md`.

## Proposal changes and current boundaries

The proposal does not prescribe a conflict-scoring formula or the insufficient-evidence status.
Detect Conflicts therefore uses a deterministic pairwise rule. For every pair, severity is the
maximum of claim disagreement and the absolute confidence gap. Disagreement is the average
confidence when normalized claims differ, and zero when they match. For example, different claims
with confidence scores `1.0` and `0.1` have disagreement `0.55`, confidence gap `0.9`, and severity
`0.9`; they are reported at threshold `0.8`. Reports require at least two accepted records (`409`
otherwise). This provides repeatable, testable output without attempting to interpret the meaning
of arbitrary prose.

The service defaults to in-memory stores; restarting it clears analyses, evidence, decisions,
consensus results, and clients. Store interfaces and PostgreSQL JDBC implementations have landed
under issue #29, Flyway schema migrations under #30, and durable idempotency and atomic
transitions under #31, and real-database integration tests under #32. The default setup still
provides no durable data; use the `postgres` profile for that. The service is deployed to Google
Cloud Run (region `us-central1`, `postgres` profile, Cloud SQL for PostgreSQL) and answers
at **https://strata-ap7lxjmjva-uc.a.run.app**. Every endpoint except `POST /clients` needs a bearer
token, so a request without one returns `401 {"error":"Missing or invalid token"}`. See "Cloud
deployment" below for what was verified.

## Authentication and client identity

The [reviewer CLI](client/README.md) can register a client and submit evidence from a JSON file.
Register once per running client program:

```bash
curl -s -X POST http://localhost:8080/clients \
  -H "Content-Type: application/json" \
  -d '{"name":"alice-laptop"}'
# → 201 {"clientId":"cli-1","name":"alice-laptop","token":"<TOKEN>","createdAt":"..."}
```

`name` is required, not blank and at most 100 characters after trimming (`400` otherwise). The
token is returned only in this response; the service stores just its SHA-256 hash. Then send it
on every call:

```bash
curl -s -X POST http://localhost:8080/analyses \
  -H "Authorization: Bearer <TOKEN>" -H "Content-Type: application/json" \
  -d '{"requestId":"demo-1","topic":"Deploy v2.0?"}'
```

**How client instances are told apart.** A client is one running program that registered and
holds its own token, not an IP address or a person. Two instances on two machines each call
`POST /clients` once, save their token, and get different `clientId`s. The service identifies
every request by its token. Registration is open and has no rate limit, tokens do not expire, and
clients are lost on restart in the default in-memory mode. Design notes:
`docs/design/0001-client-identity.md` and `docs/design/0002-per-client-scoping.md`.

**What a client can see.** An analysis belongs to the client that created it. For Submit Evidence,
Detect Conflicts, Compute Consensus and Finalize Decision, an analysis created by another client
answers `404` with the same text as an unknown id, so a client cannot tell "not yours" from "does
not exist". The check runs after the token (`401`) and request validation (`400`) and before any
state check (`409`, `422`). Request ids are scoped the same way: see "Idempotency".

The end-to-end walkthrough below includes authentication on every protected request. The later
endpoint-specific `curl` examples omit the `Authorization` header for brevity; add it to each
protected call. The Postman collections and fixture launchers do not send a token yet and need a
`{{token}}` variable.

## Idempotency

Operations that create records (Create Analysis, Submit Evidence, Finalize Decision) take a
`requestId`. The store keeps an idempotency receipt per operation and `requestId` that points at
the record the first request created, so a retry gets the original record back. Receipts live in
the store (`idempotency_receipts` on Postgres), so retries still work after a restart there.

A receipt belongs to the client that made the request: it is keyed by client, operation and
`requestId`. Two clients can use the same `requestId` without seeing each other's records, and a
client that sends another client's `requestId` for that client's analysis gets `404`, never the
other client's record.

- The receipt is claimed in the same transaction that saves the record. If two requests with the
  same `requestId` race, one wins; the other is answered from the winner's record, or `409` if
  its body differs.
- Receipts are kept for `strata.idempotency.receipt-retention` (default 30 days) and purged every
  `strata.idempotency.purge-interval` (default 1 hour). After that a `requestId` counts as new.

Writes to an existing analysis (Submit Evidence, Compute Consensus, Finalize Decision) run as one
unit while holding that analysis's lock: a Postgres row lock (`SELECT ... FOR UPDATE`), or one
lock for the whole in-memory store. The status check and the writes that depend on it cannot
interleave, so evidence is never accepted after consensus and an analysis is finalized at most
once (finding L5).

## End-to-end usage walkthrough

Operations must be called in this order for a complete run. Start the service with
`mvn spring-boot:run`, register a client, then execute the steps below in sequence. Replace
`<TOKEN>` with the token returned by registration; all following endpoints require it.

**Before you begin — register a client**
```bash
curl -s -X POST http://localhost:8080/clients \
  -H "Content-Type: application/json" \
  -d '{"name":"demo-client"}'
# → 201 {"clientId":"cli-1","name":"demo-client","token":"<TOKEN>","createdAt":"..."}

export STRATA_TOKEN="<TOKEN>"
```

**Step 1 — Create an analysis**
```bash
curl -s -X POST http://localhost:8080/analyses \
  -H "Authorization: Bearer $STRATA_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"requestId":"demo-1","topic":"Deploy v2.0?","minimumEvidenceCount":2}'
# → 201 {"analysisId":"<AID>","status":"OPEN",...}
```
Save `<AID>` for the following steps.

**Step 2 — Submit evidence (repeat for each source)**
```bash
curl -s -X POST http://localhost:8080/analyses/<AID>/evidence \
  -H "Authorization: Bearer $STRATA_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"requestId":"ev-1","sourceId":"agent-a","claim":"APPROVE","confidenceScore":0.9,"evidenceType":"review"}'

curl -s -X POST http://localhost:8080/analyses/<AID>/evidence \
  -H "Authorization: Bearer $STRATA_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"requestId":"ev-2","sourceId":"agent-b","claim":"APPROVE","confidenceScore":0.7,"evidenceType":"review"}'
```
Both return `200` with `acceptanceStatus: "ACCEPTED"`. Submit at least `minimumEvidenceCount` items before the next step.

**Step 3 — Detect conflicts (optional read)**
```bash
curl -s "http://localhost:8080/analyses/<AID>/conflicts?conflictThreshold=0.5" \
  -H "Authorization: Bearer $STRATA_TOKEN"
# → 200 {"conflictingSourcePairs":[],...}  (no conflicts — both claim APPROVE)
```
This is read-only and does not change any status.

**Step 4 — Compute consensus**
```bash
curl -s -X POST http://localhost:8080/analyses/<AID>/consensus \
  -H "Authorization: Bearer $STRATA_TOKEN"
# → 200 {"consensusResultId":"<CID>","consensusClaim":"APPROVE","consensusConfidenceScore":0.8,...}
```

Save `<CID>`. The analysis status changes to `READY`.
For two accepted `APPROVE` records with confidence scores `0.9` and `0.7`, consensus confidence
is `0.8`: the winning claim's share of total evidence weight is `1.0`, multiplied by its average
source confidence of `0.8`.

**Step 5 — Finalize decision**
```bash
curl -s -X POST http://localhost:8080/analyses/<AID>/decision \
  -H "Authorization: Bearer $STRATA_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"requestId":"dec-1","consensusResultId":"<CID>","minimumConfidenceThreshold":0.5}'
# → 200 {"decisionId":"...","analysisStatus":"FINALIZED","finalDecision":"APPROVE",...}
```
The analysis is now `FINALIZED`. Submitting new evidence or re-computing consensus returns `409`.

**Constraints summary**

| Rule | Detail |
|---|---|
| Create before submit/detect/consensus/decide | Analysis must exist |
| Submit only while `OPEN` | `READY` and `FINALIZED` analyses reject new evidence |
| Consensus requires `≥ minimumEvidenceCount` accepted records | Default is 1 |
| Decision requires a matching `consensusResultId` | Must call consensus first |
| Decision finalizes permanently | No further evidence or consensus after `FINALIZED` |

## Create Analysis and Finalize Decision (M2)

`POST /analyses` takes `requestId` and `topic` (required) plus `description` and
`minimumEvidenceCount` (optional, at least 1, default 1). It returns `201 Created`, or `200 OK` with the
original record when the same `requestId` is sent again with the same body. The same
`requestId` with a different body returns `409`.

```bash
# Good: create a new analysis
curl -s -X POST http://localhost:8080/analyses \
  -H "Content-Type: application/json" \
  -d '{"requestId":"req-1","topic":"Should we deploy v2.0?","minimumEvidenceCount":2}'
# → 201 {"analysisId":"ana-1","status":"OPEN","createdAt":"...","minimumEvidenceCount":2}

# Good: retry with same requestId → returns original (200, not 201)
curl -s -X POST http://localhost:8080/analyses \
  -H "Content-Type: application/json" \
  -d '{"requestId":"req-1","topic":"Should we deploy v2.0?","minimumEvidenceCount":2}'
# → 200 (same body)

# Bad: same requestId (req-1) but a different topic → 409
curl -s -X POST http://localhost:8080/analyses \
  -H "Content-Type: application/json" \
  -d '{"requestId":"req-1","topic":"A different topic","minimumEvidenceCount":2}'

# Bad: missing topic → 400
curl -s -X POST http://localhost:8080/analyses \
  -H "Content-Type: application/json" \
  -d '{"requestId":"req-2"}'

# Bad: minimumEvidenceCount less than 1 (0 or negative) → 400
curl -s -X POST http://localhost:8080/analyses \
  -H "Content-Type: application/json" \
  -d '{"requestId":"req-3","topic":"test","minimumEvidenceCount":0}'
```

`POST /analyses/{analysisId}/decision` takes `requestId` and `consensusResultId` (required) plus
`minimumConfidenceThreshold` (optional, 0 to 1; no check when omitted). The `consensusResultId`
must equal the id of the consensus stored for that analysis. `supportingEvidenceIds` lists only
evidence whose `acceptanceStatus` is `ACCEPTED`. A repeated `requestId` with the same analysis,
`consensusResultId` and `minimumConfidenceThreshold` returns the original decision; if any of
these differ, it returns `409`.

```bash
# Good: finalize after consensus computed (replace IDs with real ones)
curl -s -X POST http://localhost:8080/analyses/ana-1/decision \
  -H "Content-Type: application/json" \
  -d '{"requestId":"dec-1","consensusResultId":"con-1","minimumConfidenceThreshold":0.5}'
# → 200 {"decisionId":"...","finalDecision":"APPROVE","confidenceScore":0.8,...}

# Bad: reuse requestId dec-1 for a different analysis → 409 (not the old decision)
curl -s -X POST http://localhost:8080/analyses/ana-2/decision \
  -H "Content-Type: application/json" \
  -d '{"requestId":"dec-1","consensusResultId":"con-2"}'

# Bad: unknown analysisId → 404
curl -s -X POST http://localhost:8080/analyses/does-not-exist/decision \
  -H "Content-Type: application/json" \
  -d '{"requestId":"dec-2","consensusResultId":"con-1"}'

# Bad: wrong consensusResultId → 422
curl -s -X POST http://localhost:8080/analyses/ana-1/decision \
  -H "Content-Type: application/json" \
  -d '{"requestId":"dec-3","consensusResultId":"wrong-id"}'

# Bad: confidence below threshold → 422
curl -s -X POST http://localhost:8080/analyses/ana-1/decision \
  -H "Content-Type: application/json" \
  -d '{"requestId":"dec-4","consensusResultId":"con-1","minimumConfidenceThreshold":0.99}'
```

Errors are returned as `{"error": "<message>"}`:

| Status | Cause |
|---|---|
| 400 | Missing or invalid field (`requestId`, `topic`, `consensusResultId`, `minimumEvidenceCount` less than 1, threshold outside 0 to 1) |
| 404 | Analysis does not exist |
| 409    | Analysis is already `FINALIZED`, or Create Analysis `requestId` reused with a different body |
| 422 | No consensus for the analysis, `consensusResultId` mismatch, or confidence below the threshold |

Finalize Decision also returns `409` when a `requestId` is reused with a different analysis,
`consensusResultId` or threshold.

## Submit Evidence (M3)

`POST /analyses/{analysisId}/evidence` takes `analysisId` in the path and a JSON body:

```json
{
  "requestId": "evidence-request-1",
  "sourceId": "reviewer-1",
  "claim": "Accept the change",
  "confidenceScore": 0.8,
  "evidenceType": "software-review",
  "metadata": {"checks": ["security", "performance"]}
}
```

`requestId`, `sourceId`, `claim`, `confidenceScore`, and `evidenceType` are required.
Strings must be nonblank; confidence must be a finite number in the inclusive range `[0, 1]`.
`metadata` is an optional JSON object. Evidence types are caller-defined strings.

| Input | Inclusive size limit |
|---|---:|
| `analysisId`, `requestId`, `sourceId` | 128 UTF-16 code units each |
| `claim` | 4,096 UTF-16 code units |
| `evidenceType` | 64 UTF-16 code units |
| `metadata` | 8,192 bytes of compact UTF-8 JSON, including keys, values, and punctuation |

String lengths are checked after decoding and before whitespace normalization. For `metadata`,
formatting whitespace outside JSON strings does not count. Oversized inputs return `400` and
leave the request ID available for a corrected submission.
See the [Submit Evidence partitions and boundary tests](docs/partitions/api/submit-evidence.md).

The service trims surrounding whitespace from strings and collapses internal claim whitespace.
It preserves case and the meaning of claims. Confidence already uses the internal `[0, 1]` scale,
so normalization preserves its value (and canonicalizes negative zero). Missing/null metadata
normalizes to an empty object; provided metadata is copied before storing it.

Success returns `200 OK` for both first submissions and retries:

```json
{
  "evidenceId": "ev-1",
  "normalizedConfidenceScore": 0.8,
  "submittedAt": "2026-10-26T15:00:00Z",
  "acceptanceStatus": "ACCEPTED"
}
```

IDs and timestamps above are illustrative. A new submission reads an existing `OPEN` analysis
and writes one Evidence record. It does not change the analysis status. `READY` and `FINALIZED`
analyses reject new evidence. No rejected Evidence record is written on failure.

A retry with the original `requestId` and equivalent normalized fields returns the exact original
receipt, including its ID and timestamp, even after the analysis closes. Reusing that request ID
with different fields or another analysis returns `409`. Request IDs are scoped to the Submit
Evidence operation across analyses. An exact duplicate under a *new* request ID also returns
`409`: duplicate identity includes analysis, source, claim, evidence type, normalized confidence,
and metadata. The same claim from a different source is allowed. Failed requests do not reserve
request IDs. Concurrent retries and duplicate submissions create at most one evidence record.

| HTTP status | M3 behavior |
|---|---|
| 200 | Evidence accepted or original receipt returned on retry |
| 400 | Missing/blank required field, missing body, malformed JSON, invalid confidence or metadata type, or input exceeds a size limit |
| 404 | Analysis does not exist |
| 409 | Analysis is closed, incompatible request-ID reuse, or exact duplicate under a new request ID |

Good usage: create an analysis with M2, submit evidence from independent sources while it is
`OPEN`, then compute consensus. Retry network failures with the same request ID and body.
Bad usage: submit to an unknown analysis (`404`), send confidence `1.5` (`400`), send new evidence
after consensus makes the analysis `READY` (`409`), or disguise a duplicate with a new ID (`409`).
Use the test fixtures below to exercise M3 in isolation, or run the full service with M2 to create real analyses.

## M3 API tests (Postman / Newman)

In a separate terminal, start the test-only launcher from the repository root:

```bash
mvn spring-boot:test-run -Dspring-boot.run.main-class=com.strata.fixture.M3ApiTestApplication
```

Wait for `M3 fixtures ready`. This runs the real HTTP endpoint with fixture analyses `m3-open`,
`m3-ready`, and `m3-finalized`. The launcher lives under `src/test` and is excluded from the
production jar. It adds no fixture/reset HTTP endpoints. Stop it with Ctrl-C when finished.

Import `postman/m3-submit-evidence.postman_collection.json` into Postman and run the entire
collection in order. It contains 28 requests covering success, retries, incompatible reuse,
duplicates, missing/blank fields, confidence boundaries, unknown/closed analyses, and invalid JSON.
The first request generates a fresh run ID, so repeated collection runs do not collide.
M4 can import this operation folder into the shared collection.

Alternatively, run the collection with Newman (requires Node.js/npm):

```bash
npm exec --yes --package=newman@6.2.1 -- newman run postman/m3-submit-evidence.postman_collection.json
```

Collection variables default to `baseUrl=http://localhost:8080` and the fixture analysis IDs.
For another port, append `--env-var baseUrl=http://localhost:8081` to the Newman command and
start the launcher with `-Dspring-boot.run.arguments=--server.port=8081`.
With M2 implemented, the same collection can use real analysis IDs via collection/environment
variables `analysisId`, `readyAnalysisId`, and `finalizedAnalysisId`; provision those lifecycle states
before running. The collection itself does not create or close analyses.

M3 AI assistance and third-party code notes: [docs/m3-ai-usage.md](docs/m3-ai-usage.md).

## Detect Conflicts (M4)

`GET /analyses/{analysisId}/conflicts` reads accepted evidence for an existing analysis.
The optional `conflictThreshold` must be a plain decimal in `[0, 1]`; omission uses `0.6`.
Empty values, whitespace, exponents, hexadecimal notation, and type suffixes are invalid.
No request body or `requestId` is needed.
At least two **accepted** records are required. OPEN, READY, and FINALIZED analyses can
all be inspected. Rejected records and evidence belonging to other analyses are excluded.

### Conflict rules

The proposal leaves the exact algorithm open. This initial, domain-neutral rule treats
claims within an analysis as alternative categorical recommendations:

1. Sort accepted records by numeric `evidenceId` suffix (`ev-2` before `ev-10`) and compare each
   unordered pair once.
2. Skip pairs whose `sourceId` values are equal.
3. For comparison only, trim claims, collapse whitespace, and lowercase with `Locale.ROOT`.
   Return the original claims in the response.
4. Let `a` and `b` be the two `normalizedConfidenceScore` values. Claim disagreement is
   `0` for equal normalized claims and `(a + b) / 2` otherwise. The confidence gap is
   `abs(a - b)`. Pair severity is `max(disagreement, confidence gap)`.
5. Return a pair when severity is positive and `>= conflictThreshold`. A zero threshold
   still excludes identical claims with identical confidence.

Scoring uses decimal arithmetic on the stored confidence values before returning a numeric
severity, so values such as `0.7` and `0.6` correctly meet an inclusive threshold of `0.65`.

These rules detect different recommendations and large confidence differences, including
confidence differences for matching claims. They assume M3 supplies valid accepted records
with non-null identifiers/claims and normalized confidence in `[0, 1]`. They do not infer
natural-language meaning: synonyms with different spellings count as different categories.
Clients should use a consistent claim vocabulary within each analysis. The service calls no
LLM APIs. Pairwise comparison costs O(n²), with O(k) space for k reported pairs, plus sorting.

### Response and errors

Each index across the three response arrays describes the same evidence pair. Source and
claim order follows evidence-ID order. Multiple evidence pairs can have the same source pair;
they are not collapsed. No matches returns three empty arrays with HTTP 200.

```json
{
  "conflictingSourcePairs": [["agent-a", "agent-b"]],
  "conflictSeverityScores": [0.8],
  "conflictingClaims": [["APPROVE", "REJECT"]]
}
```

| Status | Meaning |
|---|---|
| `200` | Conflict report, possibly empty |
| `400` | Threshold is outside `[0, 1]` or fails the plain decimal format |
| `404` | Analysis does not exist |
| `409` | Fewer than two accepted evidence records |

Errors use the common `{"error": "..."}` body (see "Error format").
Threshold validation precedes analysis lookup. The operation changes no records, statuses,
timestamps, or ID counters, including on failures. Repeating it against unchanged data
returns the same report. Concurrent evidence submissions can affect a subsequent report;
the in-memory datastore does not provide a transactional snapshot across operations.

Using the test-only fixture server described below:

```bash
curl "http://127.0.0.1:8081/analyses/m4-conflicts/conflicts?conflictThreshold=0.8"
# 200: two conflicts, each with severity 0.8
curl "http://127.0.0.1:8081/analyses/m4-conflicts/conflicts?conflictThreshold=2"
# 400: invalid threshold; no state change
```

M4 test cases are mapped in the [service partitions](docs/partitions/units/ConflictService.md)
and [API partitions](docs/partitions/api/detect-conflicts.md).

## API tests and Postman workspace

Import `postman/Strata.postman_collection.json` and `postman/Local.postman_environment.json`
into a Postman workspace named **Strata**. The collection has one numbered folder per
operation, shared URLs, workflow ID capture, and an independent **M4 isolated tests** folder.
See [Postman instructions](postman/README.md) for fixture startup, running tests before M2/M3
merge, and the later five-operation workflow. The fixture launcher is under `src/test` and
is excluded from the production JAR.

Run `mvn clean verify` for Checkstyle, the full Java test suite, and JaCoCo coverage. The CI test
job also runs the client CLI tests with `node --test client/strata.test.mjs`. Java tests cover
all five operations, service logic, controller HTTP contracts, stores, idempotency, and exception
handling. M4 tests cover the default-threshold scoring path, response ordering, read-only store
interactions, and HTTP response serialization. The controller test mocks the service; Postman
separately exercises the live endpoint. Class and internal integration test coverage is mapped
below.

### Class and internal integration tests

| Test level | Cases |
|---|---|
| Class (`StrataStoreContract`, run by `InMemoryStoreContractTest`) | Every store saves and reads each record type, replaces records, keeps idempotency receipts per operation, refuses a second receipt for the same request, and purges old receipts. |
| Class (`ReceiptRaceTest`, `InMemoryAtomicTransitionsTest`) | A request that loses a receipt race is answered from the winner's record; concurrent creates, evidence racing consensus, and concurrent finalizes give only outcomes a serial order allows (L5). |
| External integration (`PostgresStoreContractTest`, `PostgresTransactionTest`, `PostgresAtomicTransitionsTest`, `PostgresApplicationTest`, ...) | The same store and concurrency contracts against a real Postgres 16 (Testcontainers in CI, or `STRATA_TEST_POSTGRES_URL`), plus rollback, row locks, schema constraints and the full app on the `postgres` profile. Skipped when no database or Docker is available. See [docs/testing/external-integration.md](docs/testing/external-integration.md). |
| Class (`InMemoryStoreTest`) | S1 saves and reads each record type, then verifies that reset clears them all and restarts ID allocation. |
| Internal integration (`AnalysisWorkflowIntegrationTest`) | W1 passes submitted evidence through conflict detection, consensus, and finalization. W2 checks that replaying a submission or submitting to another analysis cannot satisfy the minimum count, and that failed operations can be retried. |

The internal integration tests call Spring-wired services that share the in-memory store.
They run in `mvn verify` and need no HTTP server or external database.

For client isolation and PostgreSQL restart tests, see the
[HTTP test cases and commands](docs/partitions/api/client-isolation-and-restart.md).
The [store test report](reports/api/STORE-TESTS.md) records the boundary suite results for
both in-memory and PostgreSQL stores.

## M4 AI assistance disclosure

OpenAI Codex was used to help the M4 implementation. See [M4 AI notes](docs/M4-AI-NOTES.md) for scope and prompt notes.

## Compute Consensus (M5)

`POST /analyses/{analysisId}/consensus` groups all accepted evidence by normalized claim,
weights each group by the sum of its normalized confidence scores, and selects the claim with
the highest weight. The consensus confidence score is the winning group's share of total evidence
weight multiplied by that group's average confidence. This preserves both the strength of the
winning claim relative to alternatives and the confidence of the sources supporting it. For example,
two accepted `APPROVE` records with confidence scores `0.9` and `0.7` have a winning share of
`1.0` and average confidence of `0.8`, producing a consensus confidence score of `0.8`.
The analysis status advances from `OPEN` to `READY` and a `ConsensusResult` record is stored.
Repeating the endpoint while the analysis is `READY` returns the stored result without recomputing.
An analysis in `FINALIZED` returns `409`, even if a consensus result is already stored.

```bash
# Good: compute consensus after at least minimumEvidenceCount evidence items submitted
curl -s -X POST http://localhost:8080/analyses/ana-1/consensus
# → 200 {"consensusResultId":"con-1","consensusClaim":"APPROVE",
#         "consensusConfidenceScore":0.8,"evidenceCount":2}

# Good: idempotent — calling again returns the same result
curl -s -X POST http://localhost:8080/analyses/ana-1/consensus
# → 200 (same body)

# Bad: analysis does not exist → 404
curl -s -X POST http://localhost:8080/analyses/unknown/consensus

# Bad: not enough evidence yet (below minimumEvidenceCount) → 409
curl -s -X POST http://localhost:8080/analyses/ana-empty/consensus

# Bad: analysis already FINALIZED → 409
curl -s -X POST http://localhost:8080/analyses/ana-done/consensus
```

| Status | Cause |
|---|---|
| 200 | Consensus computed (or existing result returned) |
| 404 | Analysis does not exist |
| 409 | Fewer than `minimumEvidenceCount` accepted evidence records, no positive confidence weight (for example all accepted evidence has confidence `0`), analysis is already `FINALIZED`, or evidence has invalid data |

See the [Compute Consensus partitions](docs/partitions/api/compute-consensus.md) and
[ConsensusService partitions](docs/partitions/units/ConsensusService.md) for the boundary and
equivalence test matrix.

M5 AI assistance notes: [docs/m5-ai-usage.md](docs/m5-ai-usage.md).

## Third-party libraries and tools

Application and test dependencies are declared in `pom.xml`. Maven downloads them from Maven
Central; container base images are pulled from Docker Hub. No third-party source code is copied
into this repository.

| Library or tool | Version used | Source | Purpose |
|---|---|---|---|
| Spring Boot | 3.3.5 | [Maven Central](https://central.sonatype.com/artifact/org.springframework.boot/spring-boot) | Application framework and dependency-management BOM |
| Spring Web MVC | Managed by Spring Boot 3.3.5 | [Maven Central](https://central.sonatype.com/artifact/org.springframework/spring-webmvc) | REST endpoints |
| Spring JDBC starter | 3.3.5 | [Maven Central](https://central.sonatype.com/artifact/org.springframework.boot/spring-boot-starter-jdbc/3.3.5) | JDBC store support and connection-pool configuration |
| PostgreSQL JDBC driver | 42.7.4 (managed by Spring Boot 3.3.5) | [Maven Central](https://central.sonatype.com/artifact/org.postgresql/postgresql/42.7.4) | Runtime driver for the PostgreSQL stores |
| Cloud SQL Java Connector (PostgreSQL) | 1.31.2 | [Source](https://github.com/GoogleCloudPlatform/cloud-sql-jdbc-socket-factory) | Authenticated Cloud Run connections to Cloud SQL |
| Flyway | Managed by Spring Boot 3.3.5 | [Maven Central](https://central.sonatype.com/artifact/org.flywaydb/flyway-core) | Schema migrations for the Postgres profile |
| Testcontainers (JUnit Jupiter, PostgreSQL) | Managed by Spring Boot 3.3.5 | [Maven Central](https://central.sonatype.com/artifact/org.testcontainers/postgresql) | Throwaway Postgres for external-integration tests (test scope) |
| Spring Validation | Managed by Spring Boot 3.3.5 | [Maven Central](https://central.sonatype.com/artifact/org.springframework.boot/spring-boot-starter-validation) | Request validation support |
| Jackson | Managed by Spring Boot 3.3.5 | [Maven Central](https://central.sonatype.com/artifact/com.fasterxml.jackson.core/jackson-databind) | JSON serialization and deserialization |
| JUnit 5 and Mockito | Managed by Spring Boot 3.3.5 | [Maven Central](https://central.sonatype.com/artifact/org.springframework.boot/spring-boot-starter-test) | Automated tests and test doubles |
| Spring Boot Maven plugin | 3.3.5 | [Maven Central](https://central.sonatype.com/artifact/org.springframework.boot/spring-boot-maven-plugin) | Executable application JAR |
| Maven Checkstyle plugin | 3.4.0 | [Maven Central](https://central.sonatype.com/artifact/org.apache.maven.plugins/maven-checkstyle-plugin) | Style check |
| Checkstyle | 10.17.0 | [Maven Central](https://central.sonatype.com/artifact/com.puppycrawl.tools/checkstyle) | Google Java Style rules |
| JaCoCo Maven plugin | 0.8.12 | [Maven Central](https://central.sonatype.com/artifact/org.jacoco/jacoco-maven-plugin) | Branch coverage |
| SpotBugs Maven plugin | 4.8.6.6 | [Maven Central](https://central.sonatype.com/artifact/com.github.spotbugs/spotbugs-maven-plugin) | Static analysis |
| FindSecBugs plugin | 1.13.0 | [Maven Central](https://central.sonatype.com/artifact/com.h3xstream.findsecbugs/findsecbugs-plugin) | Security rules for SpotBugs |
| Maven PMD plugin | 3.25.0 | [Maven Central](https://central.sonatype.com/artifact/org.apache.maven.plugins/maven-pmd-plugin) | Static analysis |
| Maven | 3.9+ | [Apache Maven](https://maven.apache.org/) | Build and test tool |
| Maven build image | `maven:3.9.9-eclipse-temurin-17` | [Docker Hub](https://hub.docker.com/_/maven) | Builds the application JAR |
| Java runtime image | `eclipse-temurin:17-jre-jammy` | [Docker Hub](https://hub.docker.com/_/eclipse-temurin) | Runs the container |
| PostgreSQL image | `postgres:16-alpine` | [Docker Hub](https://hub.docker.com/_/postgres) | Database for `docker compose` |
| Docker Engine and CLI | Not pinned by the repository; local smoke test used 28.4.0 | [Docker documentation](https://docs.docker.com/engine/) | Builds and runs the container |
| Terraform CLI | 1.13.3 in CI | [HashiCorp releases](https://releases.hashicorp.com/terraform/) | Formats and validates infrastructure |
| Terraform Google provider | 7.1.1 | [Terraform Registry](https://registry.terraform.io/providers/hashicorp/google/7.1.1) | Configures Google Cloud infrastructure |
| Newman | 6.2.1 (npm) | [npmjs.com](https://www.npmjs.com/package/newman) | Optional Postman collection runner |

## AI documentation

The team used AI coding assistants across all milestones. Per-milestone records document
the tool, purpose, prompts, and token counts where available.
M3 source files carry inline `// AI-generated` comments. Other milestones are attributed
via commit `Co-Authored-By` tags (M1, M2) or per-milestone notes files.

| Milestone | Tool | Notes |
|---|---|---|
| M1 | Cursor / Claude Sonnet 5.5 | Skeleton, models, store, idempotency helper — see [docs/m1-ai-usage.md](docs/m1-ai-usage.md) and commit co-author tags |
| M2 | Cursor / Claude Sonnet 5.5 | Create Analysis, Finalize Decision, exception hierarchy — see [docs/m2-ai-usage.md](docs/m2-ai-usage.md) |
| M3 | OpenAI Codex | Submit Evidence, Postman collection — see [docs/m3-ai-usage.md](docs/m3-ai-usage.md) |
| M4 | OpenAI Codex | Detect Conflicts, Postman collection — see [docs/M4-AI-NOTES.md](docs/M4-AI-NOTES.md) |
| M5 | Cursor / Claude Sonnet 5.5 | Compute Consensus — see [docs/m5-ai-usage.md](docs/m5-ai-usage.md) |

Token counts per tool session are recorded in the per-milestone notes files where available.
For Iteration 2 W6 testing, see [Shun Yan’s usage log](docs/ai-usage/shun-yan.md).

### Iteration 2 (per person)

Iteration 2 usage is one file per teammate under
[`docs/ai-usage/`](docs/ai-usage/README.md) (Siri, Tushar, Owin, Tanmay, Dev, Shun). Each file
records tools, prompts/purpose, token totals from the tool, and AI markers. The roll-up index
lists every person and whether totals are filled.

## Project management

Tasks for the second iteration are tracked on the public GitHub Project board
[Strata Iteration 2](https://github.com/users/heysiridu/projects/2). Each task is a GitHub issue
in this repository (label `iteration-2`) with an assignee, a workstream, a reviewer and, for bug
fixes, the finding id from the [AI review](reports/static-analysis/before/ai-review.md).
Workstream owners are listed in [docs/team.md](docs/team.md). Iteration-1 tasks (M1 to M6) are
the closed issues #1 to #6.

All configuration files needed to build, run, and test the service are in this repository.
Local build and test require Java 17 and Maven 3.9+; cloud deployment has separate prerequisites.

## Cloud deployment

Terraform configuration, a manual deploy/destroy workflow, and the credential-safe runbook are
under [`infra/`](infra/) and [`docs/deployment/runbook.md`](docs/deployment/runbook.md). The
workflow uses GitHub OIDC with Workload Identity Federation, not a stored service-account key.
The service is deployed at **https://strata-ap7lxjmjva-uc.a.run.app** (Cloud Run service `strata`,
`us-central1`, Cloud SQL PostgreSQL 16, database password in Secret Manager). The evidence is in
the comments of issue [#49](https://github.com/Tanmay244/strata/issues/49), written by Dev Bahl:
the [deployment evidence](https://github.com/Tanmay244/strata/issues/49#issuecomment-7501906198)
(the commit and revision each deployment used, and a live API check with two separate clients:
missing token is `401`, a client cannot read another client's analysis, retries return the
original records, and tokens, records and receipts survived the replacement of the Cloud Run
revision) and a
[original testing checklist](https://github.com/Tanmay244/strata/issues/49#issuecomment-7502026267).
The maintained [live API testing guide](docs/deployment/live-api-testing.md) brings those steps
into the repository, with request bodies, expected responses, client isolation and persistence
checks. Start at step 3 to test the existing deployment without deploying again.

- The deployment is **manual**. Merging into `main` does not deploy; run the "Deploy Strata"
  workflow (see the runbook). The version verified in #49 is commit `19dc9a0`.
- The URL works only while the deployment exists. The workflow can also destroy it (operation
  `destroy`), and the runbook describes how to bring it back, so check the URL before relying on it.
- Registration is open, so anyone can create a client on this deployment. Use a separate client
  per person or machine and do not put real data in it.
