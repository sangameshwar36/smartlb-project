variable "project_id" {
  type        = string
  description = "GCP Project ID"
  default     = "smartlb-ai-prod"
}

variable "region" {
  type        = string
  description = "GCP primary deployment region"
  default     = "us-central1"
}

variable "environment" {
  type        = string
  description = "Environment name"
  default     = "prod"
}

variable "vpc_network_id" {
  type        = string
  description = "VPC Network ID"
  default     = "projects/smartlb-ai-prod/global/networks/smartlb-vpc"
}

variable "subnet_id" {
  type        = string
  description = "VPC Subnet ID"
  default     = "projects/smartlb-ai-prod/regions/us-central1/subnetworks/smartlb-k8s-subnet"
}

variable "db_instance_tier" {
  type        = string
  description = "Cloud SQL machine tier"
  default     = "db-custom-4-16384"
}
