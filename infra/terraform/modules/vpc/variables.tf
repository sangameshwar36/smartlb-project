variable "project_name" {
  description = "Project name prefix for resource naming"
  type        = string
  default     = "smartlb-ai"
}

variable "environment" {
  description = "Environment identifier (dev, staging, prod)"
  type        = string
}

variable "vpc_cidr" {
  description = "CIDR block for the Virtual Private Cloud (VPC)"
  type        = string
  default     = "10.0.0.0/16"
}

variable "availability_zones" {
  description = "List of AWS availability zones for multi-AZ topology"
  type        = list(string)
}

variable "public_subnet_cidrs" {
  description = "CIDR blocks for public subnets (ALB, NAT Gateways)"
  type        = list(string)
}

variable "private_app_subnet_cidrs" {
  description = "CIDR blocks for private application subnets (EKS compute nodes)"
  type        = list(string)
}

variable "private_data_subnet_cidrs" {
  description = "CIDR blocks for isolated private data subnets (RDS, ElastiCache)"
  type        = list(string)
}

variable "single_nat_gateway" {
  description = "Use a single shared NAT gateway for cost savings in dev/test"
  type        = bool
  default     = false
}

variable "tags" {
  description = "Common tags applied to all VPC resources"
  type        = map(string)
  default     = {}
}

