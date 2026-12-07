# AI usage for Owin Gong

## Session

| Date | Tool | Purpose | Input tokens | Cached input tokens | Output tokens | Total tokens |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| 2026-12-06 | OpenAI Codex | Implement and verify the Detect Conflicts work for issue #47 | 2,154,164 | 2,048,896 | 9,357 | 2,163,521 |
| 2026-12-07 | OpenAI Codex | Replace the threshold regex and verify the SpotBugs finding cleared | 1,688,391 | 1,680,768 | 3,645 | 1,692,036 |

Counts come from the difference between the Codex desktop session log’s cumulative
`token_count` records before implementation began and at the verification checkpoint.
Input includes cached conversation context. The checkpoint excludes the final write-up.

The session covered numeric evidence-ID ordering in conflict and consensus processing,
strict decimal parsing for the conflict threshold, regression tests, and partition docs.
It ran the regression tests against the original code and then ran `mvn clean verify`
on Java 17 with the fixes.

## AI-assisted source

- `Evidence.BY_ID` and its sequence parser
- `ConflictController` threshold parsing
- `ConflictService` and `ConsensusService` evidence ordering
- `ConflictServiceTest`, `ConflictControllerTest`, and the L9 regression in `ConsensusServiceTest`
