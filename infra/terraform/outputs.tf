output "artifact_registry_repository" {
  description = "Docker repository URI for Strata images."
  value       = "${var.region}-docker.pkg.dev/${var.project_id}/${google_artifact_registry_repository.images.repository_id}"
}

output "cloud_sql_connection_name" {
  description = "Cloud SQL instance connection name for the application configuration."
  value       = google_sql_database_instance.strata.connection_name
}

output "database_secret_id" {
  description = "Secret Manager secret ID; the secret value is managed outside Terraform."
  value       = google_secret_manager_secret.database_password.secret_id
}

output "service_url" {
  description = "Public Cloud Run service URL, or null until deployment is enabled."
  value       = var.deploy_service ? google_cloud_run_v2_service.strata[0].uri : null
}
