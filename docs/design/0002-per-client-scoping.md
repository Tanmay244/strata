# Design note 0002: per-client request ids and private analyses (#35)

Status: proposed. Author: Siri Du (W3). Reviewer: Owin Gong. Builds on
[0001-client-identity](0001-client-identity.md) (#34, merged) and on the receipts of #87 (W2).
The code for this note waits until #87 is on `main`, because both change the same services.

## Problem, in customer terms

Two clients share one service. Today:

| What happens | What it costs |
| --- | --- |
| Alice and Daniel both send `requestId` `r1` to Create Analysis. The service treats Daniel's call as a retry of Alice's. | Daniel is handed Alice's analysis (or a confusing 409). One customer sees another customer's data. |
| Daniel knows or guesses the id `ana-1` and sends evidence, asks for conflicts, computes consensus or finalizes it. | One customer can change or close another customer's work. |

Both come from the same fact: the service knows who the caller is (#34) but does not use it yet.

## Decisions

### 1. Request ids are scoped to the client
A repeated request is recognised by `(clientId, operation, requestId)`, not by `requestId` alone.
Two clients may use the same `requestId` and never see each other's records. The same client
sending the same `requestId` with the same body still gets the original record back (200); with a
different body it still gets 409 (L2 and L3 behaviour is unchanged).

The Postgres schema already allows this: the receipt key is `(client_id, operation, request_id)`
(V1 migration). `StrataStore.findReceipt` and `saveReceipt` take the `clientId`; the constant
`UNSCOPED_CLIENT` in `JdbcStrataStore` goes away.

### 2. Analyses are private to the client that created them
`Analysis` gets `ownerClientId`, set at creation from the token. For Submit Evidence, Detect
Conflicts, Compute Consensus and Finalize Decision, an analysis owned by someone else is answered
with `404` and exactly the body of an unknown id (`{"error": "Analysis not found: ana-1"}`). The
caller cannot tell "not yours" from "does not exist". This repeats the rule in note 0001.

Evidence and decision rows keep their `client_id` column empty. They can only be written by the
analysis owner, so the owner is already known from the analysis. This avoids new fields on
`Evidence` and `FinalDecision` and the test changes that would follow.

### 3. Order of checks
Token (401), request shape (400), ownership (404), state (409 / 422). Ownership comes before any
state check so that a stranger never learns the state of someone else's analysis.

### 4. How the service gets the client id
The token filter already stores it as the request attribute `strata.clientId`. Each controller
reads it with `@RequestAttribute` and passes it to its service as an explicit argument. An explicit
argument is easy to test with two fake clients. The cost is that tests that call the services or
build a standalone `MockMvc` must now pass a client id.

## What does not change
Request and response bodies, status codes of the happy paths, `sourceId` (who said a claim inside
an analysis, unrelated to `clientId`), `POST /clients`, and the 401 behaviour.

## Out of scope
Listing a client's analyses, sharing an analysis between clients, admin access, and unified error
bodies (L7, #39). A later migration can make `analyses.client_id` NOT NULL once no row predates
scoping; there is no stored production data today.

## Test list (partition ids follow the convention from #55)

Each id goes in the test's `@DisplayName`. "Layer" is where the test lives.

### Ownership (O)
| Id | Case | Expected | Layer |
| --- | --- | --- | --- |
| O1 | Owner calls each of the four operations | success as today | service, API |
| O2 | Another client calls each of the four operations on the analysis | 404, body equal to the unknown-id body | service, API |
| O3 | Unknown analysis id | 404 (unchanged) | service, API |
| O4 | After a rejected call from another client, the analysis is unchanged: no evidence stored, status not FINALIZED, no decision | state unchanged | service |
| O5 | Analysis created without a client id (old record) | not reachable by anyone with a token | service |

### Request id scoping (S)
| Id | Case | Expected | Layer |
| --- | --- | --- | --- |
| S1 | Two clients create with the same `requestId` | two 201 responses, two different `analysisId`s | service, API |
| S2 | Same client repeats the same body | 200, same `analysisId`, replayed | service, API |
| S3 | Same client repeats `requestId` with a different body | 409 (L2 kept) | service |
| S4 | Two clients submit evidence with the same `requestId` to their own analyses | two 200 responses, two different `evidenceId`s | service, API |
| S5 | Two clients finalize their own analyses with the same `requestId` | two 200 responses, two different `decisionId`s | service, API |
| S6 | Daniel sends Alice's `requestId` against Alice's analysis | 404, never Alice's record | service, API |
| S7 | Receipt store: same `(operation, requestId)` for two clients are independent entries | both saved, each found by its own client | store contract (in-memory and Postgres) |

### Unchanged behaviour guarded by existing tests
Missing, malformed or unknown token returns 401 before anything else (`TokenAuthFilterTest`,
`ApiBoundaryTest` H1 to H3).

## Files expected to change (after #87)
`Analysis`, the five controllers, `AnalysisService`, `EvidenceService`, `ConflictService`,
`ConsensusService`, `DecisionService`, `StrataStore`, `InMemoryStore`, `JdbcStrataStore`, the
service and controller tests that pass a client id, a new API test with two registered clients,
README (Authentication section), and `docs/partitions/api/*.md`.

## Risks
- **Test churn.** Many existing tests call services without a client id. Mitigation: one small test
  helper that supplies a default client, and the new two-client tests written separately.
- **Merge order.** The work touches the files #87 changes. It starts only after #87 is merged.
- **Guessable ids.** `ana-1`, `ana-2` are sequential. With 404 for strangers this leaks nothing;
  random ids would be a separate change.
