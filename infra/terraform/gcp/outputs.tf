output "gke_cluster_name" {
  value       = google_container_cluster.primary.name
  description = "GKE cluster name"
}

output "gke_cluster_endpoint" {
  value       = google_container_cluster.primary.endpoint
  description = "GKE cluster endpoint"
}

output "cloud_sql_private_ip" {
  value       = google_sql_database_instance.postgres.private_ip_address
  description = "Cloud SQL PostgreSQL private IP"
}

output "memorystore_host" {
  value       = google_redis_instance.cache.host
  description = "Cloud Memorystore Redis primary host"
}

output "cloud_armor_policy_id" {
  value       = google_compute_security_policy.cloud_armor.id
  description = "Cloud Armor security policy identifier"
}
