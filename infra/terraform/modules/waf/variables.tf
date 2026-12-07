variable "project_name" {
  description = "Project name"
  type        = string
}

variable "environment" {
  description = "Environment name (dev, staging, prod)"
  type        = string
}

variable "rate_limit_per_ip" {
  description = "Rate limit threshold per 5 minutes per IP"
  type        = number
  default     = 2000
}

variable "tags" {
  description = "Resource tags"
  type        = map(string)
  default     = {}
}
