variable "location" {
  type        = string
  description = "Azure deployment region"
  default     = "eastus"
}

variable "environment" {
  type        = string
  description = "Environment name"
  default     = "prod"
}

variable "subnet_id" {
  type        = string
  description = "Subnet ID for AKS"
  default     = "/subscriptions/00000000-0000-0000-0000-000000000000/resourceGroups/prod-smartlb-rg/providers/Microsoft.Network/virtualNetworks/smartlb-vnet/subnets/aks-subnet"
}

variable "db_subnet_id" {
  type        = string
  description = "Delegated subnet ID for PostgreSQL Flexible Server"
  default     = "/subscriptions/00000000-0000-0000-0000-000000000000/resourceGroups/prod-smartlb-rg/providers/Microsoft.Network/virtualNetworks/smartlb-vnet/subnets/db-subnet"
}

variable "private_dns_zone_id" {
  type        = string
  description = "Private DNS Zone ID for PostgreSQL"
  default     = "/subscriptions/00000000-0000-0000-0000-000000000000/resourceGroups/prod-smartlb-rg/providers/Microsoft.Network/privateDnsZones/smartlb.postgres.database.azure.com"
}

variable "db_admin_password" {
  type        = string
  description = "PostgreSQL administrator password (injected via Azure Key Vault)"
  sensitive   = true
  default     = "ChangeMeInProductionVault#123!"
}
