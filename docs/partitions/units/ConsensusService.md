# Compute Consensus service partitions

- **Code class:** `ConsensusService`
- **Test class:** `ConsensusServiceTest`

| Input or condition | ID | Partition | Valid? | Representative / boundary values | Expected | Test |
| --- | --- | --- | --- | --- | --- | --- |
| Accepted evidence count | P1 | Below minimum | No | Minimum `2`, accepted `1` | `409`; analysis stays `OPEN` and no result is stored | `ConsensusServiceTest.rejectsWhenMinimumEvidenceCountIsNotMet` |
| Accepted evidence count | P2 | At minimum | Yes | Minimum `2`, accepted `2` | Returns a result with the winning group's average confidence when unanimous | `ConsensusServiceTest.unanimousEvidenceConfidenceMatchesAverageSourceConfidence` |
| Accepted evidence count | P3 | Above minimum | Yes | Minimum `2`, accepted `3`; one additional rejected record | Returns a result; rejected record is ignored and analysis becomes `READY` | `ConsensusServiceTest.groupsClaimsWeightsWinnerAndUpdatesAnalysis` |
| Analysis ID | P4 | Missing or blank | No | `null`, `""`, `" "`, `"\t"` | `400`; no state change | `ConsensusServiceTest.rejectsBlankAnalysisId` |
| Analysis ID | P5 | Unknown | No | `"missing"` | `404`; no result is stored | `ConsensusServiceTest.rejectsUnknownAnalysis` |
| Analysis state | P6 | Finalized with cached consensus | No | `FINALIZED`, existing result present | `409`; stored result and state remain unchanged | `ConsensusServiceTest.rejectsFinalizedAnalysisWithExistingConsensus` |
| Existing result | P7 | Repeated request | Yes | Same analysis after first successful computation | Same result ID is returned; only one result is stored | `ConsensusServiceTest.returnsExistingConsensusForRepeatedRequest` |
| Winning confidence | P8 | Unanimous, below full confidence | Yes | Scores `0.1`, `0.2` | Result confidence is `0.15`, not `1.0` | `ConsensusServiceTest.unanimousLowConfidenceEvidenceDoesNotProduceFullConfidence` |
| Accepted evidence confidence | P9 | Non-finite | No | `NaN` | `409`; analysis stays `OPEN` and no result is stored | `ConsensusServiceTest.rejectsInvalidAcceptedEvidenceWithoutChangingAnalysis` |
| Accepted evidence confidence | P10 | Outside range | No | `-0.01`, `1.01` | `409`; analysis stays `OPEN` and no result is stored | `ConsensusServiceTest.rejectsOutOfRangeConfidenceWithoutChangingAnalysis` |
| Accepted evidence claim | P11 | Blank | No | `" "` | `409`; analysis stays `OPEN` and no result is stored | `ConsensusServiceTest.rejectsBlankClaimWithoutChangingAnalysis` |
| Accepted evidence ID | P12 | Missing | No | `""` | `409`; no result is stored | `ConsensusServiceTest.rejectsMissingEvidenceId` |
| Total accepted confidence | P13 | Zero | No | Two accepted records with score `0.0` | `409`; analysis stays `OPEN` and no result is stored | `ConsensusServiceTest.rejectsEvidenceWithZeroTotalConfidenceWithoutChangingState` |
