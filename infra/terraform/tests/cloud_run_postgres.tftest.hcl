# Plans use a mocked provider; no cloud credentials or resources are involved.
mock_provider "google" {
  override_during = plan

  mock_resource "google_sql_database_instance" {
    defaults = {
      connection_name = "strata-test:us-central1:strata-postgres"
    }
  }
}

variables {
  project_id                    = "strata-test"
  region                        = "us-central1"
  database_tier                 = "db-f1-micro"
  runtime_service_account_email = "strata-cloud-run@strata-test.iam.gserviceaccount.com"
}

run "infrastructure_only" {
  command = plan

  assert {
    condition     = google_sql_database_instance.strata.settings[0].edition == "ENTERPRISE"
    error_message = "The demo database must use Enterprise edition to support shared-core tiers."
  }

  assert {
    condition     = length(google_cloud_run_v2_service.strata) == 0
    error_message = "Infrastructure bootstrap must not deploy the service by default."
  }
}

run "postgres_deployment" {
  command = plan

  variables {
    deploy_service  = true
    container_image = "us-central1-docker.pkg.dev/strata-test/strata-images/strata:test"
    database_name   = "strata_review"
    database_user   = "strata_review_user"
    secret_id       = "strata-review-password"
  }

  assert {
    condition = one([
      for env in google_cloud_run_v2_service.strata[0].template[0].containers[0].env : env.value
      if env.name == "SPRING_PROFILES_ACTIVE"
    ]) == "postgres"
    error_message = "Cloud Run must activate PostgreSQL rather than silently use memory stores."
  }

  assert {
    condition = one([
      for env in google_cloud_run_v2_service.strata[0].template[0].containers[0].env : env.value
      if env.name == "STRATA_DB_URL"
    ]) == "jdbc:postgresql:///strata_review?socketFactory=com.google.cloud.sql.postgres.SocketFactory&cloudSqlInstance=strata-test%3Aus-central1%3Astrata-postgres&ipTypes=PUBLIC&cloudSqlRefreshStrategy=lazy"
    error_message = "The JDBC URL must target the provisioned database using the Cloud SQL connector."
  }

  assert {
    condition = one([
      for env in google_cloud_run_v2_service.strata[0].template[0].containers[0].env : env.value
      if env.name == "STRATA_DB_USER"
    ]) == "strata_review_user"
    error_message = "The database username must use the application's STRATA_DB_USER setting."
  }

  assert {
    condition = one([
      for env in google_cloud_run_v2_service.strata[0].template[0].containers[0].env :
      env.value_source[0].secret_key_ref[0].secret == "strata-review-password" &&
      env.value_source[0].secret_key_ref[0].version == "latest" && env.value == null
      if env.name == "STRATA_DB_PASSWORD"
    ])
    error_message = "The password must be supplied through Secret Manager, not plaintext Terraform values."
  }
}

run "deployment_requires_image" {
  command = plan

  variables {
    deploy_service = true
  }

  expect_failures = [google_cloud_run_v2_service.strata]
}
