output "global_database_id" {
  description = "Aurora Global Database Cluster Identifier"
  value       = aws_rds_global_cluster.smartlb_global.id
}

output "mesh_latency_dns_name" {
  description = "Route 53 Latency-Based Mesh Hostname"
  value       = "mesh.${var.domain_name}"
}

output "peering_connection_us_eu_id" {
  description = "Inter-Region VPC Peering ID US to EU"
  value       = aws_vpc_peering_connection.peering_us_to_eu.id
}

output "peering_connection_us_ap_id" {
  description = "Inter-Region VPC Peering ID US to AP"
  value       = aws_vpc_peering_connection.peering_us_to_ap.id
}
