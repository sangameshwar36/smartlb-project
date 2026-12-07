variable "primary_region" {
  description = "Primary control plane AWS region"
  type        = string
  default     = "us-east-1"
}

variable "secondary_regions" {
  description = "Federated secondary peer AWS regions"
  type        = list(string)
  default     = ["eu-central-1", "ap-south-1"]
}

variable "domain_name" {
  description = "Global mesh root domain name"
  type        = string
  default     = "smartlb.ai"
}

variable "route53_zone_id" {
  description = "Hosted zone ID for Route 53 global mesh records"
  type        = string
  default     = "Z0123456789ABCDEF"
}

variable "global_cluster_identifier" {
  description = "Identifier for Aurora Global Database mesh"
  type        = string
  default     = "smartlb-global-mesh-db"
}

variable "vpc_ids" {
  description = "Map of region to VPC ID for inter-region mesh peering"
  type        = map(string)
  default = {
    "us-east-1"    = "vpc-01111111111111111"
    "eu-central-1" = "vpc-02222222222222222"
    "ap-south-1"   = "vpc-03333333333333333"
  }
}
