# Detect Conflicts API partitions

`ConflictControllerTest` covers how `GET /analyses/{analysisId}/conflicts` binds `conflictThreshold`.

| ID | Input or condition | Representative or boundary | Expected behavior | Test |
| --- | --- | --- | --- | --- |
| P1 | Threshold omitted | Query parameter absent | `200` with parallel response arrays. Service receives `null` and applies `.6`. | `omittedThresholdIsPassedToServiceAndConflictReportIsSerialized` |
| P2 | Plain decimal in range | `0`, `1`, `.5`, `+0.5`, `-0.0` | `200`. Service receives the parsed number. | `acceptsDecimalThreshold` |
| P3 | Invalid format or range | Empty, `+`, `0.`, `0..5`, `" 0.5 "`, `0.5d`, `0.5f`, `0x1.0p-1`, `5e-1`, `-0.01`, `1.00000000000000001` | `400` | `rejectsInvalidThreshold` |
