# Cloud deployment runbook

The Terraform configuration provisions Cloud Run, Cloud SQL for PostgreSQL, Artifact Registry,
Secret Manager secret metadata, and the service identities. The deployment workflow is manual,
restricted to `main`, and requires approval through the GitHub `production` environment.
It uses GitHub OIDC and Google Workload Identity Federation; it does not use a long-lived
service-account key.

The application still uses in-memory stores and does not yet include PostgreSQL persistence.
Do not deploy the service until Dockerfile PR #75 and W2 issues #29-32 are merged, and the database
connection settings match that implementation. The Terraform resources and workflow can be
prepared before then.

## Prerequisites

- A Google Cloud project with billing enabled and permission to enable APIs, create service
  accounts and IAM bindings, and create Cloud SQL and Cloud Run resources.
- Terraform 1.13.3, the Google Cloud CLI, and Docker for local bootstrap and validation.
- The repository's `main` branch and GitHub Actions enabled.

Check the currently selected local account and project before using the CLI:

```bash
gcloud auth list
gcloud config get-value project
gcloud projects describe "$PROJECT_ID" \
  --format="value(projectId,projectNumber,lifecycleState)"
gcloud billing projects describe "$PROJECT_ID"
gcloud services list --enabled --project="$PROJECT_ID"
```

These are read-only checks. Do not post their output publicly if it includes account or project
details. If local access is not available, a project administrator can run the one-time bootstrap
from Google Cloud Shell instead.

## One-time bootstrap

The bootstrap creates a versioned, private GCS state bucket, GitHub's Workload Identity Federation
pool/provider, and dedicated deployer and Cloud Run service accounts. Its local Terraform state
contains resource metadata, not passwords or credential files. Keep it private and do not commit it.

Authenticate locally with user credentials (not a downloaded service-account key), then apply the
bootstrap:

```bash
gcloud auth application-default login
gcloud config set project "$PROJECT_ID"
terraform -chdir=infra/bootstrap init
terraform -chdir=infra/bootstrap apply \
  -var="project_id=$PROJECT_ID" \
  -var="region=$GCP_REGION" \
  -var="state_bucket_name=strata-tfstate-$PROJECT_ID" \
  -var="github_repository=Tanmay244/strata"
```

Record the non-secret outputs for GitHub repository variables:

```bash
terraform -chdir=infra/bootstrap output -raw state_bucket_name
terraform -chdir=infra/bootstrap output -raw workload_identity_provider
terraform -chdir=infra/bootstrap output -raw deployer_service_account
terraform -chdir=infra/bootstrap output -raw runtime_service_account
```

In repository **Settings > Secrets and variables > Actions > Variables**, set:

| Variable | Value |
|---|---|
| `GCP_PROJECT_ID` | Project ID |
| `GCP_REGION` | Chosen deployment region |
| `TF_STATE_BUCKET` | `state_bucket_name` bootstrap output |
| `GCP_WORKLOAD_IDENTITY_PROVIDER` | `workload_identity_provider` bootstrap output |
| `GCP_DEPLOYER_SERVICE_ACCOUNT` | `deployer_service_account` bootstrap output |
| `RUNTIME_SERVICE_ACCOUNT_EMAIL` | `runtime_service_account` bootstrap output |
| `CLOUD_SQL_TIER` | Cloud SQL tier selected for the project budget |
| `STRATA_DATASOURCE_URL` | JDBC URL agreed with W2 after persistence is merged |

Create a GitHub environment named `production` and configure required reviewers before using the
workflow. The workload identity provider requires both this repository's `main` branch and the
`production` environment claim.
No GitHub secret is needed for GCP authentication: the workflow exchanges its short-lived OIDC
token for Google credentials. Avoid storing a downloaded service-account JSON key as a GitHub
secret; it is long-lived and is not supported by this workflow.

## Create infrastructure and deploy

Initialize the application Terraform root with the remote state bucket, then create the database,
secret metadata, and Artifact Registry repository without creating a Cloud Run service:

```bash
terraform -chdir=infra/terraform init \
  -backend-config="bucket=$TF_STATE_BUCKET" \
  -backend-config="prefix=strata/production"
terraform -chdir=infra/terraform apply \
  -var="project_id=$PROJECT_ID" \
  -var="region=$GCP_REGION" \
  -var="database_tier=$CLOUD_SQL_TIER" \
  -var="runtime_service_account_email=$RUNTIME_SERVICE_ACCOUNT_EMAIL"
```

The database password is deliberately not managed by Terraform, so it is never stored in
Terraform state. In Google Cloud Console, create the application database user in Cloud SQL, then
add the same password as a new version of the `strata-db-password` secret in Secret Manager. Do
not put the password in GitHub variables, workflow inputs, source files, Terraform variables, or
chat. The runtime service account has access to that secret.

After W2 persistence is merged, confirm that `STRATA_DATASOURCE_URL` matches its JDBC driver and
Cloud SQL connection approach. Then open **Actions > Deploy Strata**, choose `deploy`, and run it
from `main`. The workflow builds and pushes the image to Artifact Registry, applies Terraform,
and prints the Cloud Run URL. Cloud Run is publicly reachable; the application still requires a
bearer token except for client registration.

Register a demo client against the resulting URL. The response includes a token only once; store it
securely and share it with the mentor through a private channel, never in the repository or
workflow logs.

## Destroy and recreate

In **Actions > Deploy Strata**, choose `destroy`, set `confirm_destroy`, and run it from `main`.
The protected workflow destroys the Cloud Run service, Cloud SQL database/instance, Artifact
Registry repository, and application secret. This deletes application data and may incur costs
until complete. The bootstrap state bucket and Workload Identity Federation remain, so the
application infrastructure can be recreated by dispatching `deploy` after restoring the database
secret version and user.

To remove the bootstrap resources too, first destroy the application infrastructure and preserve
any Terraform state you still need. The bootstrap state bucket is versioned and will not be
automatically emptied; delete its objects and old generations only when you have intentionally
discarded that state, then destroy `infra/bootstrap` locally.

## Local validation

```bash
terraform fmt -check -recursive infra
terraform -chdir=infra/bootstrap init -backend=false
terraform -chdir=infra/bootstrap validate
terraform -chdir=infra/terraform init -backend=false
terraform -chdir=infra/terraform validate
```

These checks do not contact or modify a Google Cloud project. The GitHub CI workflow runs the same
format and validation checks. A real plan or deployment requires project access and is not run by
pull-request CI.
