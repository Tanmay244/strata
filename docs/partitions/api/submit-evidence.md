# Equivalence partitions: Submit Evidence

`POST /analyses/{analysisId}/evidence` calls `EvidenceService.submitEvidence`. The tests below
exercise the service directly (`EvidenceServiceTest`) and through HTTP request binding with
MockMvc (`EvidenceControllerTest`). An existing `OPEN` analysis and a valid body are the default
fixtures. The tables use HTTP statuses for service results as well as API responses.

The service validates the analysis ID and body before it checks for a replay. For a new
submission it then checks the analysis and looks for a duplicate. A rejected submission writes
no evidence and leaves any unused request ID available for a corrected submission.

## Request body and required text

Text limits are inclusive, measured in UTF-16 code units before trimming or collapsing whitespace.
The maximum is 128 for `analysisId`, `requestId`, and `sourceId`, 4,096 for `claim`, and 64 for
`evidenceType`.

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| Body | B1 | Valid JSON object | Yes | Valid fields on an open analysis | 200, receipt returned | `EvidenceControllerTest.returnsReceiptAndReplaysIdenticalJson` |
| Body | B2 | Missing or null | No | No body, `null` | 400 | `EvidenceServiceTest.rejectsMissingBodyAndMissingConfidence`, `EvidenceControllerTest.missingBodyReturns400`, `EvidenceControllerTest.invalidJsonOrBodyReturns400` |
| Body | B3 | Malformed JSON or wrong shape | No | `{`, `[]` | 400 | `EvidenceControllerTest.invalidJsonOrBodyReturns400` |
| Required text | T1 | Missing or blank | No | Field omitted, `null`, `""`, whitespace only | 400 | `EvidenceServiceTest.rejectsMissingAndBlankRequiredFields`, `EvidenceServiceTest.rejectsMissingAnalysisId`, `EvidenceControllerTest.missingFieldsReturn400`, `EvidenceControllerTest.invalidJsonOrBodyReturns400` |
| Required text | T2 | Below the maximum, nonblank | Yes | Length 127 (IDs), 4,095 (claim), 63 (type) | 200, evidence stored | `EvidenceServiceTest.validatesAnalysisIdLength`, `EvidenceControllerTest.validatesTextFieldLengths` |
| Required text | T3 | At the maximum | Yes | Length 128 (IDs), 4,096 (claim), 64 (type) | 200, evidence stored | `EvidenceServiceTest.validatesAnalysisIdLength`, `EvidenceControllerTest.validatesTextFieldLengths` |
| Required text | T4 | Above the maximum | No | Length 129 (IDs), 4,097 (claim, including leading whitespace), 65 (type) | 400, no insert or request ID reservation | `EvidenceServiceTest.validatesAnalysisIdLength`, `EvidenceServiceTest.rejectsOversizedClaimBeforeTrimming`, `EvidenceControllerTest.validatesTextFieldLengths` |

`analysisId` is required by the HTTP route. The direct service test covers a missing path value
and uses fixture IDs at the length boundaries so the checks reach length validation and lookup.

## Confidence and metadata

The metadata limit is 8,192 bytes of compact UTF-8 JSON, including keys, values, punctuation,
and escaping. Request formatting whitespace outside string values is excluded. The boundary
tests use an accented character to distinguish byte length from character count.

| Input | ID | Partition | Valid? | Representative / boundary values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| `confidenceScore` | C1 | Missing | No | `null`, field omitted | 400 | `EvidenceServiceTest.rejectsMissingBodyAndMissingConfidence`, `EvidenceControllerTest.missingFieldsReturn400` |
| `confidenceScore` | C2 | Finite and in range | Yes | `-0.0`, `0`, `0.8`, `1` | 200, value preserved with negative zero canonicalized | `EvidenceServiceTest.acceptsConfidenceBoundaries`, `EvidenceServiceTest.persistsNormalizedEvidenceAndReturnsReceipt`, `EvidenceControllerTest.returnsReceiptAndReplaysIdenticalJson` |
| `confidenceScore` | C3 | Outside the range, nonfinite, or not a number | No | `-0.01`, `1.01`, NaN, infinities, `"not-a-number"` | 400 | `EvidenceServiceTest.rejectsInvalidConfidence`, `EvidenceControllerTest.rejectsInvalidMemberTypes` |
| `metadata` | M1 | Absent, null, or empty | Yes | Omitted, `null`, `{}` | 200, normalized to an empty object | `EvidenceServiceTest.normalizedEquivalentRetryReturnsOriginal` |
| `metadata` | M2 | Nonempty object below limit | Yes | Nested object, 8,191 bytes | 200, stored | `EvidenceServiceTest.persistsNormalizedEvidenceAndReturnsReceipt`, `EvidenceControllerTest.validatesMetadataByteLength` |
| `metadata` | M3 | At limit | Yes | 8,192 bytes | 200, stored | `EvidenceControllerTest.validatesMetadataByteLength` |
| `metadata` | M4 | Above limit | No | 8,193 bytes | 400, no insert | `EvidenceControllerTest.validatesMetadataByteLength` |
| `metadata` | M5 | Not a JSON object | No | `"not-an-object"` | 400 | `EvidenceControllerTest.rejectsInvalidMemberTypes` |

## Analysis state, retries, and duplicates

| Input or state | ID | Partition | Valid? | Representative values | Expected | Test(s) |
| --- | --- | --- | --- | --- | --- | --- |
| Analysis state | A2 | Unknown analysis | No | Unrecognized ID | 404 | `EvidenceServiceTest.missingAnalysisDoesNotReserveRequestId`, `EvidenceControllerTest.unknownAnalysisReturns404` |
| Analysis state | A3 | Closed analysis receiving new evidence | No | `READY`, `FINALIZED` | 409, no insert | `EvidenceServiceTest.rejectsNewEvidenceForClosedAnalysis`, `EvidenceControllerTest.closedAnalysisReturns409` |
| Evidence | S1 | New evidence for an open analysis | Yes | New request ID and distinct evidence | 200, receipt and one new record, analysis stays `OPEN` | `EvidenceServiceTest.persistsNormalizedEvidenceAndReturnsReceipt`, `EvidenceServiceTest.differentEvidenceCreatesDistinctRecords`, `EvidenceControllerTest.returnsReceiptAndReplaysIdenticalJson` |
| Replay | R1 | Same request ID and equivalent normalized evidence | Yes | Exact retry, normalized-equivalent retry, concurrent retry, or retry after finalization | 200, original receipt, no extra record | `EvidenceServiceTest.retryReturnsOriginalEvenAfterAnalysisCloses`, `EvidenceServiceTest.normalizedEquivalentRetryReturnsOriginal`, `EvidenceServiceTest.concurrentRetriesCreateOneRecord`, `EvidenceControllerTest.returnsReceiptAndReplaysIdenticalJson` |
| Replay | R2 | Same request ID with incompatible input | No | Different analysis, source, claim, confidence, type, or metadata | 409, no extra record | `EvidenceServiceTest.incompatibleRetryIsConflict`, `EvidenceServiceTest.requestIdCannotReplayEvidenceFromAnotherAnalysis`, `EvidenceControllerTest.duplicatesAndIncompatibleRetriesReturn409` |
| Duplicate | R3 | New request ID with identical normalized evidence | No | Same evidence under a new request ID, sequentially or concurrently | 409 for duplicate, one record stored overall | `EvidenceServiceTest.identicalEvidenceWithNewRequestIdIsRejectedWithoutReservingId`, `EvidenceServiceTest.concurrentExactDuplicatesWithDifferentIdsCreateOneRecord`, `EvidenceControllerTest.duplicatesAndIncompatibleRetriesReturn409` |
