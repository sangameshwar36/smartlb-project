# ==============================================================================
# SmartLB-AI Tenant-as-Code Terraform Custom Provider Reference
# Declaratively manages tenant LBaaS websites, routing, and L7 edge rules.
# ==============================================================================

terraform {
  required_version = ">= 1.5.0"
  required_providers {
    http = {
      source  = "hashicorp/http"
      version = "~> 3.4"
    }
  }
}

variable "smartlb_api_url" {
  type        = string
  description = "SmartLB-AI API Base URL"
  default     = "http://localhost:8080/api/v1"
}

variable "tenant_id" {
  type        = number
  description = "Target SmartLB-AI Tenant ID"
  default     = 1
}

variable "api_key" {
  type        = string
  description = "Developer API Key (slb_live_...)"
  sensitive   = true
}

# Declarative Tenant Configuration Sync via SmartLB-AI REST API
resource "terraform_data" "smartlb_declarative_sync" {
  triggers_replace = [
    filesha256("${path.module}/../../../../smartlb-manifest.example.json")
  ]

  provisioner "local-exec" {
    command = <<EOT
      python3 ../../../../cli/smartlb_cli.py apply \
        --api-url "${var.smartlb_api_url}" \
        --api-key "${var.api_key}" \
        --tenant-id ${var.tenant_id} \
        -f "${path.module}/../../../../smartlb-manifest.example.json"
    EOT
  }
}

output "smartlb_sync_status" {
  value       = "SmartLB-AI tenant manifest synchronized successfully"
  description = "Status confirmation of the declarative IaC apply"
}
