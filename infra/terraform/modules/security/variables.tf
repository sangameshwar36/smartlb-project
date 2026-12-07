variable "project_name" {
  type        = string
  default     = "smartlb-ai"
}

variable "environment" {
  type        = string
}

variable "vpc_id" {
  description = "Target VPC ID"
  type        = string
}

variable "vpc_cidr" {
  description = "VPC CIDR block"
  type        = string
}

variable "tags" {
  type        = map(string)
  default     = {}
}

