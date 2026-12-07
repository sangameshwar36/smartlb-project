variable "project_name" {
  type    = string
  default = "smartlb-ai"
}

variable "environment" {
  type = string
}

variable "kubernetes_version" {
  description = "Target Kubernetes minor version"
  type        = string
  default     = "1.31"
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Private application subnet IDs for EKS worker nodes"
  type        = list(string)
}

variable "cluster_role_arn" {
  type = string
}

variable "node_role_arn" {
  type = string
}

variable "cluster_security_group_id" {
  type = string
}

variable "node_security_group_id" {
  type = string
}

variable "kms_key_arn" {
  description = "KMS Key ARN for Kubernetes Secrets envelope encryption"
  type        = string
}

variable "instance_types" {
  description = "EC2 instance types for EKS managed node group"
  type        = list(string)
  default     = ["t3.medium", "t3a.medium"]
}

variable "desired_capacity" {
  type    = number
  default = 2
}

variable "min_capacity" {
  type    = number
  default = 2
}

variable "max_capacity" {
  type    = number
  default = 6
}

variable "capacity_type" {
  description = "ON_DEMAND or SPOT"
  type        = string
  default     = "ON_DEMAND"
}

variable "tags" {
  type    = map(string)
  default = {}
}

