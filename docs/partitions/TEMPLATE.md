# Equivalence partitions: <unit or endpoint>

Copy this file to `docs/partitions/units/<Class>.md` for a unit or
`docs/partitions/api/<operation>.md` for an endpoint. Name the code and test classes near the top.
An endpoint document may link to both service and API tests for the same contract.

- Assign short IDs such as `P1` or `T3`, unique within the document. Keep IDs stable when adding
  rows. Split distinct outcomes into separate rows and include the nearest values on each side
  of a limit, the limit itself, and missing or malformed input where applicable.
- Start JUnit `@DisplayName` with the matching IDs, followed by ` | ` and the expected behavior.
  Use commas when a test exercises multiple partitions, for example
  `@DisplayName("P2, P3 | Accept counts at and above the minimum")`. For parameterized tests,
  use `name = "{displayName} [{arguments}]"` or put the case's ID in the invocation name.
- In the table, list the Java test method names (`TestClass.method` if there is more than one
  class) or the exact Postman request names. If a test is pending, write `No test yet`.
- Specify what a test should assert, including HTTP status or returned value and any relevant
  state changes. For checks that depend on state or validation order, describe the fixture and
  keep earlier checks valid so the test reaches the intended partition.

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| `minimumEvidenceCount` | P1 | Below minimum | No | `-1`, `0` | Rejected with 400 | `rejectsNegativeMinimumEvidenceCount`, `rejectsZeroMinimumEvidenceCount` |
| `minimumEvidenceCount` | P2 | At minimum | Yes | `1` | Analysis created with minimum of 1 | `acceptsMinimumEvidenceCountAtLowerBoundary` |
| `minimumEvidenceCount` | P3 | Above minimum | Yes | `2` | Analysis created with minimum of 2 | `acceptsMinimumEvidenceCountAboveLowerBoundary` |
| `minimumEvidenceCount` | P4 | Omitted | Yes | Field absent | Analysis created with default minimum of 1 | `defaultsMinimumEvidenceCountToOne` |
