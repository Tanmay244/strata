# Compute Consensus API partitions

- **Endpoint:** `POST /analyses/{analysisId}/consensus`
- **Controller:** `ConsensusController`
- **Controller tests:** `ConsensusControllerTest`
- **HTTP boundary test:** `ApiBoundaryTest`

| Input or condition | ID | Partition | Representative / boundary | Expected | Test |
| --- | --- | --- | --- | --- | --- |
| Accepted evidence count | C1 | Below minimum | Minimum `2`, accepted `1` | `409`; after adding the missing evidence, retry returns `200` | `ApiBoundaryTest.computeConsensusCountBoundary` |
| Accepted evidence count | C2 | At minimum | Minimum `2`, accepted `2` | `200`; response has a consensus ID, claim, score, and count `2` | `ApiBoundaryTest.computeConsensusCountBoundary` |
| Accepted evidence count | C3 | Above minimum | Minimum `2`, accepted `3` | `200`; response evidence count is `3` | `ApiBoundaryTest.computeConsensusCountBoundary` |
| Successful response | C4 | Serialized result | Consensus response with ID, claim, score, and evidence count | `200` with the expected JSON body | `ConsensusControllerTest.returnsConsensusResponse` |
| Successful response | C5 | Content type | JSON request | `200` with JSON-compatible response content type | `ConsensusControllerTest.exposesJsonContentType` |
| Service error | C6 | Missing analysis | Unknown analysis ID | Service `404` is returned as HTTP `404` | `ConsensusControllerTest.mapsServiceErrorsToHttpStatus` |
| Analysis state | C7 | Finalized | Finalized analysis with stored consensus | `409` | `ConsensusControllerTest.finalizedAnalysisWithExistingConsensusReturnsConflict` |

The parameterized HTTP boundary test uses `@DisplayName("C1, C2, C3 | Compute Consensus minimum evidence count")`.
Its invocation names include each partition ID and input value.
