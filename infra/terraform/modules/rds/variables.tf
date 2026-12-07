variable "project_name" {
  type    = string
  default = "smartlb-ai"
}

variable "environment" {
  type = string
}

variable "subnet_ids" {
  description = "Private isolated data subnet IDs"
  type        = list(string)
}

variable "security_group_ids" {
  description = "RDS Security Group IDs"
  type        = list(string)
}

variable "kms_key_arn" {
  description = "KMS Key ARN for storage encryption"
  type        = string
}

variable "instance_class" {
  type    = string
  default = "db.t4g.medium"
}

variable "allocated_storage" {
  type    = number
  default = 20
}

variable "max_allocated_storage" {
  type    = number
  default = 100
}

variable "multi_az" {
  type    = bool
  default = false
}

variable "database_name" {
  type    = string
  default = "smartlb"
}

variable "admin_username" {
  type    = string
  default = "smartlb_admin"
}

variable "deletion_protection" {
  type    = bool
  default = false
}

variable "backup_retention_period" {
  type    = number
  default = 7
}

variable "tags" {
  type    = map(string)
  default = {}
}

