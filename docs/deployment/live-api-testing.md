# Live API deployment and testing

Use this guide to deploy a reviewed version and test the full workflow on the hosted API.
It includes authentication, analysis/evidence/consensus/decision requests, idempotent retries,
client isolation and persistence across revisions. For API definitions, see the
[README](../../README.md#endpoints).
For the command-line review panel, follow the separate [client E2E checklist](../../client/E2E.md).

The [original verification](https://github.com/Tanmay244/strata/issues/49#issuecomment-7501906198)
used deployed commit `19dc9a042757ecfb686a15c9d9465821e93e76e4`. A later merge into main
does not automatically deploy: the workflow is manual. If testing the existing service without
redeploying, start at step 3. Use steps 1–2 when a new deployment is needed.

### 1. Confirm deployment prerequisites

- Follow the [deployment runbook](runbook.md) for bootstrap, infrastructure-only apply, database user and password-secret setup if starting from an empty project.
- Confirm all seven repository variables exist: `GCP_PROJECT_ID`, `GCP_REGION`, `TF_STATE_BUCKET`, `GCP_WORKLOAD_IDENTITY_PROVIDER`, `GCP_DEPLOYER_SERVICE_ACCOUNT`, `RUNTIME_SERVICE_ACCOUNT_EMAIL`, `CLOUD_SQL_TIER`.
- Confirm the `production` environment restricts deployment to main and requires approval.
- Use reviewed, merged code with passing CI. Record the exact commit being deployed.

### 2. Deploy through GitHub Actions and Terraform

Open [Deploy Strata](https://github.com/Tanmay244/strata/actions/workflows/deploy.yml) → **Run workflow** → **main** → operation **deploy** → leave **confirm_destroy unchecked**. Complete the production approval.

Wait for OIDC authentication, remote-state initialization, image build/push and Terraform apply to pass. Inspect the Terraform summary for unexpected deletion/replacement. Record the run URL and commit. Do not update the service directly through `gcloud` or the Console.

### 3. Verify resources and startup

In [Cloud Run](https://console.cloud.google.com/run?project=strata-517022), confirm `strata` has a ready revision serving 100% of traffic and the expected commit-tagged image. Logs should show PostgreSQL connection, successful Flyway validation/migration and successful application startup.

Confirm [Cloud SQL](https://console.cloud.google.com/sql/instances?project=strata-517022) has a runnable `strata-postgres` instance and database `strata`. Confirm the password secret has an enabled version in [Secret Manager](https://console.cloud.google.com/security/secret-manager?project=strata-517022). Do not read or publish the secret value for verification.

Read-only CLI alternatives:

```bash
gcloud run services describe strata --project=strata-517022 --region=us-central1 \
  --format='json(status.latestReadyRevisionName,status.traffic,status.conditions)'
gcloud sql instances describe strata-postgres --project=strata-517022 \
  --format='json(state,databaseVersion,settings.tier,settings.edition)'
gcloud secrets versions list strata-db-password --project=strata-517022
gcloud storage ls gs://strata-tfstate-strata-517022/strata/production/default.tfstate
```

### 4. Prepare the API client

Use Postman or an equivalent HTTP client. Base URL: `https://strata-ap7lxjmjva-uc.a.run.app`. The [Postman collection](../../postman/Strata.postman_collection.json) is also available.

Create local variables `baseUrl`, `runId` (a fresh unique value for each complete test), `tokenA`, `tokenB`, `analysisId`, `conflictAnalysisId`, and `consensusResultId`. The `{{...}}` strings below are client-variable placeholders, not literal API values. Use `Content-Type: application/json` for JSON bodies. Keep tokens in private/local secret storage; do not export or commit them.

### 5. Check authentication and register two clients

Without Authorization, send `POST {{baseUrl}}/analyses` with the body in step 6: expect **401**. Repeat with an invalid bearer token: expect **401**.

Send `POST {{baseUrl}}/clients`, without Authorization:

```json
{"name":"W5 verification A"}
```

Expect **201**; save the returned token privately as `tokenA`. Repeat with name `W5 verification B` and save `tokenB`. Registration returns each token only once. For steps 6–10, use `Authorization: Bearer {{tokenA}}`.

### 6. Create an analysis and test its retry

`POST {{baseUrl}}/analyses`:

```json
{"requestId":"{{runId}}-create","topic":"W5 verification","minimumEvidenceCount":2}
```

Expect **201**; save `analysisId` and the response. Resend the identical body with the same token: expect **200**, with the same analysis ID. Do not generate a new request ID when testing a retry.

### 7. Submit evidence

`POST {{baseUrl}}/analyses/{{analysisId}}/evidence`:

```json
{"requestId":"{{runId}}-evidence-1","sourceId":"source-1","claim":"APPROVE","confidenceScore":0.9,"evidenceType":"deployment-verification","metadata":{"check":"w5"}}
```

Expect **200** and `acceptanceStatus: ACCEPTED`. Save the complete request and response, including evidence ID and timestamp.

Submit a second body to the same URL:

```json
{"requestId":"{{runId}}-evidence-2","sourceId":"source-2","claim":"APPROVE","confidenceScore":0.7,"evidenceType":"deployment-verification","metadata":{"check":"w5"}}
```

Expect **200 / ACCEPTED**. Save this request/response too. `evidenceType` is required.

### 8. Detect conflicts and compute consensus

- `GET {{baseUrl}}/analyses/{{analysisId}}/conflicts?conflictThreshold=0.5`: expect **200** and no conflicting pairs. The confidence gap is only 0.2.
- `POST {{baseUrl}}/analyses/{{analysisId}}/consensus`, with no body: expect **200**, `evidenceCount: 2`, `consensusClaim: APPROVE`, and `consensusConfidenceScore: 0.8`. Save `consensusResultId` and the response.

### 9. Finalize and verify decision retries

`POST {{baseUrl}}/analyses/{{analysisId}}/decision`:

```json
{"requestId":"{{runId}}-decision","consensusResultId":"{{consensusResultId}}","minimumConfidenceThreshold":0.95}
```

Expect **422**. Change only `minimumConfidenceThreshold` to `0.5` and resend: expect **200**, `analysisStatus: FINALIZED`, and both supporting evidence IDs. Save this successful body and complete response.

- Replay that successful body unchanged: expect **200** and the identical decision response.
- Reuse its request ID but change threshold to `0.6`: expect **409**.
- Call `POST {{baseUrl}}/analyses/{{analysisId}}/consensus` again: expect **409**, because the analysis is finalized.

### 10. Verify a real disagreement

Create another analysis using step 6's body with request ID `{{runId}}-conflict-create`; save its ID as `conflictAnalysisId` without overwriting the original `analysisId`.

Submit two evidence bodies to `POST {{baseUrl}}/analyses/{{conflictAnalysisId}}/evidence`:

```json
{"requestId":"{{runId}}-conflict-1","sourceId":"source-1","claim":"APPROVE","confidenceScore":0.8,"evidenceType":"deployment-verification"}
```

```json
{"requestId":"{{runId}}-conflict-2","sourceId":"source-2","claim":"REJECT","confidenceScore":0.8,"evidenceType":"deployment-verification"}
```

Both should return **200 / ACCEPTED**. `GET {{baseUrl}}/analyses/{{conflictAnalysisId}}/conflicts?conflictThreshold=0.5` should return one conflicting pair with severity **0.8**. Save that response.

### 11. Verify client isolation

Switch Authorization to `Bearer {{tokenB}}`:

- `GET {{baseUrl}}/analyses/{{analysisId}}/conflicts?conflictThreshold=0.5`: expect **404**.
- POST the exact step 6 create body, including the same request ID: expect **201** and a different analysis ID belonging to client B. Save it separately. Replaying with B returns **200** and B's ID, never A's ID.

### 12. Verify persistence through a new deployment

Keep the same tokens, request bodies and responses. At the next authorized deployment of reviewed code, repeat step 2 through the normal workflow. Confirm a **different ready revision** serves **100% traffic** before replaying requests. An unchanged Terraform apply/no-op does not test cross-revision persistence. Do not destroy/recreate the database for this test. Replay within the configured receipt-retention period (30 days by default); expired receipts do not guarantee the same retry behavior.

Using the original saved requests, verify:

| Replay/read | Expected result on the new revision |
|---|---|
| Create as A | 200, original A analysis ID |
| Both evidence submissions as A | 200, exact original receipts including IDs/timestamps |
| Original successful decision as A | 200, exact original decision response |
| Changed decision body under original request ID | 409 |
| Consensus on finalized analysis | 409 |
| Conflict results for both A analyses | Same results as before |
| Create as B | 200, original B analysis ID |
| B reads A's analysis | 404 |

All of these passed across revisions `strata-00001-j8x` → `strata-00002-g4n` in the linked evidence. This verifies application-revision persistence, not a database restart or disaster-recovery exercise.

### 13. Record results and diagnose failures

Keep commit, workflow URL, before/after revision names, Terraform summary, timestamps, expected/actual HTTP statuses and sanitized response comparisons. Never attach bearer tokens, password values, credential files or raw private test state.

If a check fails, capture its status and sanitized error, inspect workflow and revision logs, and fix code/configuration through a reviewed PR and normal deploy. Do not blindly repeat non-idempotent registration or overwrite the saved pre-deployment results.

### 14. Optional teardown after testing is finished

Use the [destroy/recreate instructions](runbook.md#destroy-and-recreate). **Destroy is destructive and is not part of the persistence test.** It removes application resources/data; bootstrap state storage and identities remain. Verify successful teardown before assuming the main running-resource charges have stopped.

