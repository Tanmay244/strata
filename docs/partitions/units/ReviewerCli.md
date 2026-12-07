# Reviewer CLI input partitions

`client/strata.test.mjs` starts the CLI as a Node subprocess. The HTTP cases use a loopback
service test double to check requests and responses. The input-validation cases exercise the CLI
before a request can reach the service. The [live checklist](../../../client/E2E.md) exercises
the same command against Strata. Server field sizes and API-level partitions are documented in
the [service README](../../../README.md#endpoints).

| ID | Input or condition | Representative cases | Expected | Test |
| --- | --- | --- | --- | --- |
| P1 | Valid registration and saved profile | Named client, HTTP base URL, `--profile` | Registers and saves the token for a subsequent submission | `registers and submits reviewer evidence with a reusable identity` |
| P2 | Existing profile | Register twice to the same path | Reports the existing file without a second registration request | `registers and submits reviewer evidence with a reusable identity` |
| P3 | Token and URL configuration, request replay | `--base-url` overrides environment, profile token or `STRATA_TOKEN`, same request ID | Sends the selected token and repeats the same request bodies on retry | `registers and submits reviewer evidence with a reusable identity` |
| P4 | Complete review panel | Two reviews at the minimum, three above it | Calls create, evidence, conflicts, consensus and finalize in order | `runs the review panel in order and stops when consensus fails` |
| P5 | Consensus failure | Service returns `409` | Reports the failed step and makes no decision request | `runs the review panel in order and stops when consensus fails` |
| P6 | Invalid command, arguments or client name | Unknown command or option, missing or extra argument, request ID on register, blank name | Exits with an argument error before HTTP | `shows help and rejects invalid arguments and blank registration names` |
| P7 | Invalid base URL | Unparseable URL, FTP, embedded credentials, query or fragment | Exits with an invalid URL error before HTTP | `rejects malformed base URLs and unsupported URL components` |
| P8 | Missing or unusable profile | Missing file, malformed JSON, null, blank token, different service URL | Explains why the profile cannot supply credentials | `rejects missing, unreadable, or mismatched registration profiles` |
| P9 | Token rejected by the service | Unknown bearer token, `401` on create | Reports `401` with a token hint and sends no evidence | `reports an unauthorized response before submitting evidence` |
| P10 | Review file unreadable as JSON | Missing file or malformed JSON | Exits with a file or JSON error | `rejects unusable review input before making HTTP requests` |
| P11 | Invalid topic or panel size | Null input, missing or blank topic, absent or non-list reviews, zero reviews, one review for `run` | Rejects before analysis creation | `rejects unusable review input before making HTTP requests` |
| P12 | Invalid review field | Missing or blank source, claim or type, missing or string score, `-0.01`, `1.01`, nonfinite score, array metadata | Reports the review index and rejects before analysis creation | `rejects unusable review input before making HTTP requests` |
| P13 | Invalid request ID | Empty, spaces only, surrounding whitespace, 101 characters | Exits with a request ID error | `rejects request IDs outside the CLI bounds` |
| P14 | Valid review | One review for `submit`, scores `0`, `0.01`, `0.99`, `1`, omitted, null or object metadata | Sends one accepted review and preserves its score and metadata | `submits one review at confidence and request ID boundaries` |
| P15 | Valid request ID | 1, 99 or 100 characters, omitted | Sends the supplied ID or generates one when omitted, and derives the evidence idempotency key | `submits one review at confidence and request ID boundaries` |
| P16 | Help | `--help` | Prints usage and exits successfully | `shows help and rejects invalid arguments and blank registration names` |
