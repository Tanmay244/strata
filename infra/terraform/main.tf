locals {
  application_services = toset([
    "artifactregistry.googleapis.com",
    "run.googleapis.com",
    "secretmanager.googleapis.com",
    "sqladmin.googleapis.com",
  ])
}

resource "google_project_service" "application" {
  for_each = local.application_services

  project            = var.project_id
  service            = each.value
  disable_on_destroy = false
}

resource "google_artifact_registry_repository" "images" {
  project       = var.project_id
  location      = var.region
  repository_id = var.repository_id
  description   = "Container images for Strata."
  format        = "DOCKER"

  depends_on = [google_project_service.application]
}

resource "google_sql_database_instance" "strata" {
  project             = var.project_id
  name                = var.database_instance_name
  region              = var.region
  database_version    = "POSTGRES_16"
  deletion_protection = false

  settings {
    tier            = var.database_tier
    disk_size       = 10
    disk_autoresize = true

    backup_configuration {
      enabled                        = true
      start_time                     = "03:00"
      point_in_time_recovery_enabled = true
    }

    ip_configuration {
      ipv4_enabled = true
    }
  }

  depends_on = [google_project_service.application]
}

resource "google_sql_database" "strata" {
  project  = var.project_id
  name     = var.database_name
  instance = google_sql_database_instance.strata.name
}

resource "google_secret_manager_secret" "database_password" {
  project   = var.project_id
  secret_id = var.secret_id

  replication {
    auto {}
  }

  depends_on = [google_project_service.application]
}

resource "google_secret_manager_secret_iam_member" "runtime_password_access" {
  project   = var.project_id
  secret_id = google_secret_manager_secret.database_password.secret_id
  role      = "roles/secretmanager.secretAccessor"
  member    = "serviceAccount:${var.runtime_service_account_email}"
}

resource "google_cloud_run_v2_service" "strata" {
  count = var.deploy_service ? 1 : 0

  project             = var.project_id
  name                = var.service_name
  location            = var.region
  ingress             = "INGRESS_TRAFFIC_ALL"
  deletion_protection = false

  template {
    service_account = var.runtime_service_account_email

    scaling {
      max_instance_count = var.max_instance_count
    }

    volumes {
      name = "cloudsql"

      cloud_sql_instance {
        instances = [google_sql_database_instance.strata.connection_name]
      }
    }

    containers {
      image = var.container_image

      ports {
        container_port = 8080
      }

      resources {
        limits = {
          cpu    = "1"
          memory = "512Mi"
        }
      }

      env {
        name  = "SPRING_DATASOURCE_URL"
        value = var.database_url
      }

      env {
        name  = "SPRING_DATASOURCE_USERNAME"
        value = var.database_user
      }

      env {
        name = "SPRING_DATASOURCE_PASSWORD"

        value_source {
          secret_key_ref {
            secret  = google_secret_manager_secret.database_password.secret_id
            version = "latest"
          }
        }
      }

      volume_mounts {
        name       = "cloudsql"
        mount_path = "/cloudsql"
      }
    }
  }

  depends_on = [
    google_project_service.application,
    google_secret_manager_secret_iam_member.runtime_password_access,
  ]

  lifecycle {
    precondition {
      condition     = trimspace(var.container_image) != ""
      error_message = "container_image is required when deploy_service is true."
    }
    precondition {
      condition     = trimspace(var.database_url) != ""
      error_message = "database_url is required when deploy_service is true."
    }
  }
}

resource "google_cloud_run_v2_service_iam_member" "public_invoker" {
  count = var.deploy_service ? 1 : 0

  project  = var.project_id
  location = var.region
  name     = google_cloud_run_v2_service.strata[0].name
  role     = "roles/run.invoker"
  member   = "allUsers"
}
