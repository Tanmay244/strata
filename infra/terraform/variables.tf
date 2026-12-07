variable "project_id" {
  description = "Google Cloud project that hosts Strata."
  type        = string
}

variable "region" {
  description = "Google Cloud region for Strata resources."
  type        = string
}

variable "runtime_service_account_email" {
  description = "Runtime service account email output by the bootstrap configuration."
  type        = string
}

variable "database_tier" {
  description = "Cloud SQL machine tier selected for the project budget and workload."
  type        = string
}

variable "database_instance_name" {
  description = "Cloud SQL instance name."
  type        = string
  default     = "strata-postgres"
}

variable "database_name" {
  description = "PostgreSQL database name."
  type        = string
  default     = "strata"
}

variable "database_user" {
  description = "Application database username; provision the corresponding password in Secret Manager."
  type        = string
  default     = "strata_app"
}

variable "database_url" {
  description = "JDBC URL expected by the persistence implementation."
  type        = string
  default     = ""
}

variable "secret_id" {
  description = "Secret Manager secret containing the application database password."
  type        = string
  default     = "strata-db-password"
}

variable "repository_id" {
  description = "Artifact Registry Docker repository ID."
  type        = string
  default     = "strata-images"
}

variable "service_name" {
  description = "Cloud Run service name."
  type        = string
  default     = "strata"
}

variable "container_image" {
  description = "Container image URI to deploy when deploy_service is true."
  type        = string
  default     = ""
}

variable "deploy_service" {
  description = "Whether to create or update the Cloud Run service."
  type        = bool
  default     = false
}

variable "max_instance_count" {
  description = "Maximum number of Cloud Run instances."
  type        = number
  default     = 3

  validation {
    condition     = var.max_instance_count >= 1
    error_message = "max_instance_count must be at least 1."
  }
}
