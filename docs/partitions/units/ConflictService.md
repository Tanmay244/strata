# Evidence ID ordering partitions

Tests cover numeric evidence ID ordering in `ConflictService` and `ConsensusService` (L9).

| ID | Input or condition | Representative or boundary | Expected behavior | Test |
| --- | --- | --- | --- | --- |
| P1 | Unsorted generated IDs, omitted threshold | `ev-10`, `ev-2` | `ev-2` first, with aligned source pairs, scores and claims | `ConflictServiceTest.defaultThresholdReturnsAlignedConflictWithoutChangingEvidence` |
| P2 | Equivalent claims with unsorted generated IDs | `ev-10` with `approve`, `ev-2` with `APPROVE` | Consensus returns `APPROVE` from `ev-2` | `ConsensusServiceTest.preservesClaimSpellingFromLowestNumericEvidenceId` |
