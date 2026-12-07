# AI usage for Owin Gong, client CLI

| Date | Tool | Issue | Input tokens | Cached input tokens | Output tokens | Total tokens |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| 2026-12-06 | OpenAI Codex | #42 | 2,096,674 | 2,070,784 | 7,820 | 2,104,494 |

Counts are the difference between the Codex desktop session log's cumulative token counts
before the implementation turn and at the verification checkpoint. Input includes cached
conversation context. Cached input is part of the input total.

Codex implemented and tested the standalone CLI in `client/strata.mjs` and
`client/strata.test.mjs`, and added the example input and usage instructions. Verification
covered the CLI test, a run and retry against a local service, and `mvn clean verify` on Java 17.
