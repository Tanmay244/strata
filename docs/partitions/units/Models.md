# Equivalence partitions: models and timestamps

Code: `com.strata.model.Evidence#BY_ID`, `com.strata.common.Timestamps`.

Tests: `EvidenceOrderingTest`, `TimestampsTest`. That each model survives a store round trip
field by field is covered by `ST2`, `ST6`, `ST11`, `ST13` and `C2` in
[StrataStore.md](StrataStore.md); the models themselves are plain getters and setters.

AI-assisted (Claude Code); see `docs/ai-usage/tushar-mittal.md`.

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| `Evidence.BY_ID` | M1 | Generated ids of different lengths | Yes | `ev-100`, `ev-10`, `ev-2` | `ev-2`, `ev-10`, `ev-100` (numeric, not text order) | `generatedIdsSortNumerically` |
| `Evidence.BY_ID` | M2 | Generated ids around and past the `long` limit | Yes | `ev-9223372036854775807`, `…808`, `ev-99999999999999999999` | Numeric order, no overflow | `hugeGeneratedIdsSortNumerically` |
| `Evidence.BY_ID` | M3 | Ids that are not generated | Yes | `ev-x`, `custom-b` next to `ev-3` | `ev-3` first, then the others by text | `otherIdsSortAfterGeneratedOnesByText` |
| `Evidence.BY_ID` | M4 | Missing id | Yes | `null` | Sorted last | `missingIdSortsLast` |
| `Evidence.BY_ID` | M5 | Equal ids | Yes | `ev-7`, `ev-7` | Compare as `0` | `equalIdsCompareEqual` |
| `Timestamps.now()` | T1 | Any call | Yes | 20 calls | Nanoseconds divisible by 1000 (microsecond precision, kept exactly by Postgres) | `truncatesToMicroseconds` |
| `Timestamps.now()` | T2 | Compared with the clock | Yes | `Instant.now()` read right after | Not later than the clock | `isNotInTheFuture` |
