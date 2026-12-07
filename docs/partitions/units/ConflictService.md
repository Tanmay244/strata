# Detect Conflicts service partitions

| ID | Input or condition | Representative or boundary | Expected behavior | Test |
| --- | --- | --- | --- | --- |
| P1 | Unsorted generated IDs, omitted threshold | `ev-10`, `ev-2` | `ev-2` first, with aligned source pairs, scores and claims | `ConflictServiceTest.defaultThresholdReturnsAlignedConflictWithoutChangingEvidence` |

`ConsensusServiceTest.preservesClaimSpellingFromLowestNumericEvidenceId` also covers L9.
Within one normalized claim group, the claim from `ev-2` takes precedence over the spelling
from `ev-10`.
