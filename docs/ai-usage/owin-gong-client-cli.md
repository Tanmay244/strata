# AI usage for Owin Gong, client CLI

| Date | Tool | Issue | Input tokens | Cached input tokens | Output tokens | Total tokens |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| 2026-12-06 | OpenAI Codex | #42 | 2,096,674 | 2,070,784 | 7,820 | 2,104,494 |
| 2026-12-07 | OpenAI Codex | #43 | 2,326,717 | 2,296,960 | 6,801 | 2,333,518 |
| 2026-12-07 | OpenAI Codex | #44, #45 | 1,697,996 | 1,693,184 | 4,845 | 1,702,841 |
| 2026-12-07 | OpenAI Codex | PR #81 source attribution | 1,566,263 | 1,562,240 | 1,925 | 1,568,188 |
| 2026-12-07 | OpenAI Codex | PRs #79 and #81 rule follow-up | 4,002,725 | 3,987,328 | 13,360 | 4,016,085 |

Counts are the difference between the Codex desktop session log's cumulative token counts
before the implementation turn and at the verification checkpoint. Input includes cached
conversation context. Cached input is part of the input total.

Codex implemented and tested the standalone CLI in `client/strata.mjs` and
`client/strata.test.mjs`, and added the example input and usage instructions. Verification
covered the CLI test, a run and retry against a local service, and `mvn clean verify` on Java 17.

For #43, Codex implemented the `run` command and tested its HTTP call order and failure handling.
Verification also covered a complete local review-panel run and retry.

For #44 and #45, Codex updated the client instructions and wrote the end-to-end checklist.
It ran the checklist twice against the local service with a fresh client profile each time.

For the rule follow-up, Codex added missing source markers on PR #79, mapped CLI input
partitions to tests, and added the Node suite to the existing GitHub test job. Java 17
verification passed in both checkouts, and the Node tests passed locally.
