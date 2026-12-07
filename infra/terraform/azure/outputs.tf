output "aks_cluster_name" {
  value       = azurerm_kubernetes_cluster.aks.name
  description = "AKS cluster name"
}

output "aks_kube_config" {
  value       = azurerm_kubernetes_cluster.aks.kube_config_raw
  sensitive   = true
  description = "Raw kubeconfig for AKS"
}

output "postgres_fqdn" {
  value       = azurerm_postgresql_flexible_server.postgres.fqdn
  description = "PostgreSQL Flexible Server FQDN"
}

output "redis_hostname" {
  value       = azurerm_redis_cache.redis.hostname
  description = "Azure Cache for Redis primary hostname"
}

output "frontdoor_waf_policy_id" {
  value       = azurerm_frontdoor_firewall_policy.waf.id
  description = "Azure Front Door WAF policy ID"
}
