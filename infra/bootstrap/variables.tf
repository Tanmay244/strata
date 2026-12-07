variable "project_id" {
  description = "Google Cloud project that will host Strata."
  type        = string
}

variable "region" {
  description = "Google Cloud region for the state bucket and Strata resources."
  type        = string
}

variable "state_bucket_name" {
  description = "Globally unique GCS bucket name for the application Terraform state."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9][a-z0-9._-]{1,61}[a-z0-9]$", var.state_bucket_name))
    error_message = "state_bucket_name must be a valid lowercase GCS bucket name."
  }
}

variable "github_repository" {
  description = "GitHub repository allowed to authenticate through Workload Identity Federation."
  type        = string

  validation {
    condition     = can(regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$", var.github_repository))
    error_message = "github_repository must use the OWNER/REPOSITORY format."
  }
}
