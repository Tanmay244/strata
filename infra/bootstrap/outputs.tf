output "state_bucket_name" {
  description = "GCS bucket used for application Terraform state."
  value       = google_storage_bucket.terraform_state.name
}

output "workload_identity_provider" {
  description = "Full provider resource name for the GitHub Actions auth step."
  value       = google_iam_workload_identity_pool_provider.github.name
}

output "deployer_service_account" {
  description = "Service account impersonated by GitHub Actions."
  value       = google_service_account.deployer.email
}

output "runtime_service_account" {
  description = "Service account used by Cloud Run."
  value       = google_service_account.runtime.email
}
