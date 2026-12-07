terraform {
  required_version = ">= 1.5.0"
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 5.0"
    }
  }
}

provider "google" {
  project = var.project_id
  region  = var.region
}

# Google Kubernetes Engine (GKE) Autopilot Cluster
resource "google_container_cluster" "primary" {
  name     = "${var.environment}-smartlb-gke"
  location = var.region

  enable_autopilot = true

  ip_allocation_policy {}

  network    = var.vpc_network_id
  subnetwork = var.subnet_id

  private_cluster_config {
    enable_private_nodes    = true
    enable_private_endpoint = false
    master_ipv4_cidr_block  = "172.16.0.0/28"
  }

  workload_identity_config {
    workload_pool = "${var.project_id}.svc.id.goog"
  }
}

# Cloud SQL for PostgreSQL 16 (Multi-Zone HA)
resource "google_sql_database_instance" "postgres" {
  name             = "${var.environment}-smartlb-postgres"
  database_version = "POSTGRES_16"
  region           = var.region

  settings {
    tier              = var.db_instance_tier
    availability_type = "REGIONAL"
    disk_size         = 100
    disk_type         = "PD_SSD"

    backup_configuration {
      enabled                        = true
      point_in_time_recovery_enabled = true
      start_time                     = "03:00"
    }

    ip_configuration {
      ipv4_enabled    = false
      private_network = var.vpc_network_id
      require_ssl     = true
    }
  }

  deletion_protection = true
}

# Cloud Memorystore for Redis
resource "google_redis_instance" "cache" {
  name           = "${var.environment}-smartlb-redis"
  tier           = "STANDARD_HA"
  memory_size_gb = 5
  region         = var.region

  authorized_network = var.vpc_network_id
  transit_encryption_mode = "SERVER_AUTHENTICATION"
  redis_version = "REDIS_7_0"
}

# Cloud Armor Security Policy (WAF)
resource "google_compute_security_policy" "cloud_armor" {
  name        = "${var.environment}-smartlb-cloud-armor"
  description = "Cloud Armor WAF for SmartLB-AI multi-tenant ingress"

  rule {
    action   = "deny(403)"
    priority = 1000
    match {
      expr {
        expression = "evaluatePreconfiguredExpr('cce-default-owasp-top-10')"
      }
    }
    description = "OWASP Top 10 mitigation"
  }

  rule {
    action   = "rate_based_ban"
    priority = 2000
    match {
      versioned_expr = "SRC_IPS_V1"
      config {
        src_ip_ranges = ["*"]
      }
    }
    rate_limit_options {
      conform_action = "allow"
      exceed_action  = "deny(429)"
      rate_limit_threshold {
        count        = 1000
        interval_sec = 60
      }
    }
    description = "Global IP rate limiting (1000 req / min)"
  }

  rule {
    action   = "allow"
    priority = 2147483647
    match {
      versioned_expr = "SRC_IPS_V1"
      config {
        src_ip_ranges = ["*"]
      }
    }
    description = "Default allow rule"
  }
}
