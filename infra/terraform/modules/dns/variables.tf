variable "project_name" {
  type        = string
  description = "Project name identifier"
}

variable "environment" {
  type        = string
  description = "Deployment environment (dev, staging, prod)"
}

variable "domain_name" {
  type        = string
  description = "Root domain name for Route 53 zone and TLS certificates"
}

variable "primary_alb_dns_name" {
  type        = string
  default     = ""
  description = "DNS name of the primary stable Application Load Balancer"
}

variable "primary_alb_zone_id" {
  type        = string
  default     = ""
  description = "Route 53 hosted zone ID of the primary ALB"
}

variable "canary_alb_dns_name" {
  type        = string
  default     = ""
  description = "DNS name of the canary Application Load Balancer"
}

variable "canary_alb_zone_id" {
  type        = string
  default     = ""
  description = "Route 53 hosted zone ID of the canary ALB"
}

variable "stable_dns_weight" {
  type        = number
  default     = 100
  description = "DNS routing weight for stable production endpoint (0-255)"
}

variable "canary_dns_weight" {
  type        = number
  default     = 0
  description = "DNS routing weight for canary deployment endpoint (0-255)"
}

variable "secondary_alb_dns_name" {
  type        = string
  default     = ""
  description = "DNS name of the secondary DR standby Application Load Balancer"
}

variable "secondary_alb_zone_id" {
  type        = string
  default     = ""
  description = "Route 53 hosted zone ID of the secondary DR ALB"
}

variable "tags" {
  type        = map(string)
  default     = {}
  description = "Metadata tags"
}
