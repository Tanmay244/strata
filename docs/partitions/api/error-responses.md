# Equivalence partitions: error responses (all endpoints)

Code under test: `GlobalExceptionHandler` (one `@RestControllerAdvice` for every controller) and
`TokenAuthFilter` (401, outside the controllers). Issue #39, finding L7.

The rule: every error has the content type `application/json` and a body with exactly one field,
`error`, a non-blank string. Before this change there were three formats: `{"error": ...}`
(client registration, Create Analysis, Finalize Decision), Spring's default
`{timestamp, status, error, path}` without the reason (Submit Evidence, Compute Consensus, framework
errors) and `application/problem+json` (Detect Conflicts).

Tests: `ErrorResponseFormatTest` (full application, over HTTP) checks the format for each row;
`GlobalExceptionHandlerTest` checks the handler methods directly. The Postman collection asserts the
same body for Detect Conflicts.

AI disclosure: drafted with Claude Code, checked by the author. See `docs/ai-usage/`.

## Where an error comes from

| Source | Id | Partition | Valid? | Representative values | Expected status | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| token filter | E1 | missing, malformed or unknown token | invalid | no `Authorization` header | 401, `{"error":"Missing or invalid token"}` | `ErrorResponseFormatTest.missingTokenIsUnauthorized` |
| our exception (`InvalidRequestException`) | E2, E15 | invalid body field | invalid | Create Analysis without `topic`; Register Client without `name` | 400 | `createAnalysisInvalidInput`, `registerClientInvalidInput` |
| `ResponseStatusException` from a service | E3 | unknown analysis, Submit Evidence | invalid | `ana-missing` | 404, reason text kept (`Analysis does not exist`) | `submitEvidenceErrors` |
| `ResponseStatusException` | E4 | invalid evidence input | invalid | evidence without `claim` | 400 | `submitEvidenceErrors` |
| `ResponseStatusException` | E5 | unknown analysis, Compute Consensus | invalid | `ana-missing` | 404 | `computeConsensusErrors` |
| `ResponseStatusException` | E6 | no accepted evidence | invalid | fresh analysis | 409 | `computeConsensusErrors` |
| `ResponseStatusException` | E7 | bad `conflictThreshold` | invalid | `2` | 400 | `detectConflictsErrors` |
| `ResponseStatusException` | E8 | unknown analysis, Detect Conflicts | invalid | `ana-missing` | 404 | `detectConflictsErrors` |
| `ResourceNotFoundException` | E9 | unknown analysis, Finalize Decision | invalid | `ana-missing` | 404 | `finalizeDecisionErrors` |
| `UnprocessableException` | E10 | no consensus yet | invalid | `consensusResultId` `con-1` | 422 | `finalizeDecisionErrors` |
| Spring, before the controller | E11 | malformed JSON | invalid | `{not json` | 400 | `malformedJsonIsBadRequest` |
| Spring | E12 | wrong HTTP method | invalid | `GET /analyses` | 405, `Allow` header kept | `wrongMethodIsNotAllowed` |
| Spring | E13 | wrong media type | invalid | `text/plain` body | 415 | `wrongMediaTypeIsUnsupported` |
| Spring | E14 | unknown path | invalid | `/no/such/path` | 404 | `unknownPathIsNotFound` |

## Handler behavior that needs no HTTP

| Input | Id | Partition | Expected | Test(s) |
| --- | --- | --- | --- | --- |
| unexpected exception | H1 | any other exception | 500, fixed text `Internal server error`; the original message is not exposed | `GlobalExceptionHandlerTest.unexpectedExceptionMapsTo500WithoutLeakingTheMessage` |
| exception without a message | H2 | message null or blank | the standard reason of the status (for example `Not Implemented`) | `missingMessageFallsBackToTheStatusReason` |
| `ResponseStatusException` | H3 | status and reason | status kept, reason becomes `error`, JSON content type | `responseStatusExceptionKeepsItsStatusAndReason` |
| our four exceptions | H4 | 400, 404, 409, 422 | matching status, `error` is the message | the four earlier tests in `GlobalExceptionHandlerTest` |

## Not covered
- Errors raised by Tomcat itself before Spring sees the request (for example a request line that is
  too long) still use Tomcat's page.
- The wording of messages is not part of the contract; only the shape and the status code are.
