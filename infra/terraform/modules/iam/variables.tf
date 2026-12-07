variable "project_name" {
  type    = string
  default = "smartlb-ai"
}

variable "environment" {
  type = string
}

variable "oidc_provider_arn" {
  description = "EKS OpenID Connect Provider ARN for IRSA"
  type        = string
  default     = ""
}

variable "oidc_provider_url" {
  description = "EKS OpenID Connect Provider URL without https://"
  type        = string
  default     = ""
}

variable "s3_bucket_arn" {
  description = "ARN of the SmartLB S3 backup/reports bucket"
  type        = string
  default     = "*"
}

variable "kms_key_arn" {
  description = "ARN of the KMS encryption key"
  type        = string
  default     = "*"
}

variable "tags" {
  type    = map(string)
  default = {}
}

