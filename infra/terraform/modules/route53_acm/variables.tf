variable "project_name" {
  type    = string
  default = "smartlb-ai"
}

variable "environment" {
  type = string
}

variable "domain_name" {
  description = "Apex or base domain (e.g. smartlb.ai)"
  type        = string
}

variable "alb_dns_name" {
  description = "Target ALB DNS name"
  type        = string
  default     = ""
}

variable "alb_zone_id" {
  description = "Target ALB canonical hosted zone ID"
  type        = string
  default     = ""
}

variable "tags" {
  type    = map(string)
  default = {}
}

