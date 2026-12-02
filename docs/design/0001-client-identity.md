# Design note 0001: client identity (#34)

Status: proposed, Tuesday 2026-12-01. Author: Siri (W3). Affects: W4 (client), W6 (API tests), W2 (persistence).
**If this breaks something for you, say so on issue #34 by Thursday Dec 3, 8 PM ET. Silence means agreed.**

## Why
The service cannot tell callers apart. Anyone who guesses `ana-1` can finalize it, two clients
that pick the same `requestId` collide (finding L12), and the rubric asks that the README
explain how instances of a client are told apart. A **client** is one running program that has
registered and holds its own token. It is not an IP address and not a person.

## The contract (what Owin and Shun Yan need)

### 1. Register: `POST /clients` (no token needed)
Request:
```json
{"name": "alice-laptop"}
```
`name` is required, not blank, at most 100 characters.

Response `201`:
```json
{"clientId": "cli-1", "name": "alice-laptop", "token": "Zk3v...43 chars...", "createdAt": "2026-12-02T15:00:00Z"}
```
The token is shown **once**; the service stores only its SHA-256 hash. Errors: `400` for a missing,
blank or too long `name`.

### 2. Every other endpoint requires the token
```
Authorization: Bearer <token>
```
A missing, malformed or unknown token returns `401`:
```json
{"error": "Missing or invalid token"}
```
with the response header `WWW-Authenticate: Bearer`. Check order: token (401) comes first, then
the existing validation (400), ownership (404), state (409/422).

### 3. Ownership: analyses are private to their creator
The service stamps the caller's `clientId` on each analysis. For `submit evidence`, `detect
conflicts`, `compute consensus` and `finalize decision`, an analysis created by another client
returns `404` with the same body as a truly unknown id (`{"error": "Analysis not found: ana-1"}`),
so existence is not leaked.

### What stays the same
All request and response bodies of the five existing operations. Only the header is new.
`sourceId` (who said a claim inside an analysis) is unrelated to `clientId`; sources do not need
tokens. Many sources can submit through one client.

## How instances are told apart (for the README)
Each running client instance calls `POST /clients` once, saves its token (the CLI will keep it in a
local file), and reuses it. Two instances on two machines register separately and get different
`clientId`s. The service identifies a request by its token, never by IP address.

## Implementation plan
- `ClientController`, `ClientService`, `ClientStore` (an **interface**, in-memory implementation now so
  W2 can swap in Postgres), `TokenAuthFilter` (a servlet filter that sets `clientId` on the request).
- Token: 32 random bytes from `SecureRandom`, URL-safe Base64; stored as a SHA-256 hash.
- `ownerClientId` added to `Analysis`; the ownership check is added in #35 together with scoping
  `requestId` per client (keys become `(clientId, requestId)`), so #34 stays small.
- `POST /clients` is the only endpoint exempt from the filter.

## For the other workstreams
- **Owin (client):** send the header on every call; provide a `register` command that saves the token.
- **Shun Yan (API tests):** each test class registers a client in setup and sends the header; add
  cases for missing, malformed and unknown tokens (401) and for cross-client access (404).
- **Tushar (persistence):** replace the in-memory `ClientStore` with a table
  (`clients(id, name, token_hash, created_at)`); clients are lost on restart until then.

## Known limitations (will go in the README)
- Registration is open: anyone can register. No rate limiting or revocation or expiry in iteration 2.
- A token is a bearer secret: whoever holds it is that client. Use HTTPS in the cloud (Cloud Run provides it).
- Analyses cannot be shared between clients (a possible future extension).
- Error bodies use the current `{"error": ...}` shape; #39 will unify the formats across endpoints.
