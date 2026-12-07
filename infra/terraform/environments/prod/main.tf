terraform {
  required_version = ">= 1.7.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.70"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.6"
    }
    tls = {
      source  = "hashicorp/tls"
      version = "~> 4.0"
    }
  }

  # Production remote state backend with state locking
  # backend "s3" {
  #   bucket         = "smartlb-ai-terraform-state-prod"
  #   key            = "prod/terraform.tfstate"
  #   region         = "us-east-1"
  #   dynamodb_table = "smartlb-ai-terraform-locks-prod"
  #   encrypt        = true
  # }
}

provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project     = var.project_name
      Environment = var.environment
      ManagedBy   = "Terraform"
      Owner       = "SRE-Team"
      CostCenter  = "Production-Infrastructure"
      Compliance  = "SOC2-ISO27001"
    }
  }
}

locals {
  tags = {
    Project     = var.project_name
    Environment = var.environment
    Tier        = "Production"
  }
}

# 1. Production High-Availability VPC across 3 Availability Zones with 3 dedicated NAT Gateways
module "vpc" {
  source = "../../modules/vpc"

  project_name              = var.project_name
  environment               = var.environment
  vpc_cidr                  = "10.0.0.0/16"
  availability_zones        = ["${var.aws_region}a", "${var.aws_region}b", "${var.aws_region}c"]
  public_subnet_cidrs       = ["10.0.1.0/24", "10.0.2.0/24", "10.0.3.0/24"]
  private_app_subnet_cidrs   = ["10.0.10.0/24", "10.0.11.0/24", "10.0.12.0/24"]
  private_data_subnet_cidrs  = ["10.0.20.0/24", "10.0.21.0/24", "10.0.22.0/24"]
  single_nat_gateway        = false # 3 independent NAT Gateways for fault isolation across AZs
  tags                      = local.tags
}

# 2. Strict Security Groups & KMS Customer Managed Key
module "security" {
  source = "../../modules/security"

  project_name = var.project_name
  environment  = var.environment
  vpc_id       = module.vpc.vpc_id
  vpc_cidr     = module.vpc.vpc_cidr
  tags         = local.tags
}

# 3. Production ECR Repositories with KMS Encryption & Immutable Tags
module "ecr" {
  source = "../../modules/ecr"

  project_name = var.project_name
  environment  = var.environment
  kms_key_arn  = module.security.kms_key_arn
  tags         = local.tags
}

# 4. S3 Artifacts, Compliance & DR Backups Bucket
module "s3" {
  source = "../../modules/s3"

  project_name = var.project_name
  environment  = var.environment
  kms_key_arn  = module.security.kms_key_arn
  tags         = local.tags
}

# 5. Production EKS Cluster (Dedicated On-Demand Compute with Auto-Recovery)
module "eks" {
  source = "../../modules/eks"

  project_name              = var.project_name
  environment               = var.environment
  vpc_id                    = module.vpc.vpc_id
  subnet_ids                = module.vpc.private_app_subnet_ids
  cluster_role_arn          = module.iam.eks_cluster_role_arn
  node_role_arn             = module.iam.eks_nodes_role_arn
  cluster_security_group_id = module.security.eks_cluster_security_group_id
  node_security_group_id    = module.security.eks_nodes_security_group_id
  kms_key_arn               = module.security.kms_key_arn

  instance_types   = ["m6g.xlarge", "m6i.xlarge", "t3.large"]
  desired_capacity = 3
  min_capacity     = 3
  max_capacity     = 12
  capacity_type    = "ON_DEMAND"
  tags             = local.tags
}

# 6. IAM Roles for Service Accounts (IRSA)
module "iam" {
  source = "../../modules/iam"

  project_name      = var.project_name
  environment       = var.environment
  oidc_provider_arn = module.eks.oidc_provider_arn
  oidc_provider_url = module.eks.oidc_provider_url
  s3_bucket_arn     = module.s3.bucket_arn
  kms_key_arn       = module.security.kms_key_arn
  tags              = local.tags
}

# 7. Production Multi-AZ PostgreSQL Database
module "rds" {
  source = "../../modules/rds"

  project_name            = var.project_name
  environment             = var.environment
  subnet_ids              = module.vpc.private_data_subnet_ids
  security_group_ids      = [module.security.rds_security_group_id]
  kms_key_arn             = module.security.kms_key_arn
  instance_class          = "db.m6g.large"
  allocated_storage       = 100
  max_allocated_storage   = 500
  multi_az                = true # Synchronous Multi-AZ standby replica
  deletion_protection     = true # Accidental deletion protection
  backup_retention_period = 30   # 30-day point-in-time recovery window
  tags                    = local.tags
}

# 8. Production Multi-AZ ElastiCache Redis Cluster
module "elasticache" {
  source = "../../modules/elasticache"

  project_name               = var.project_name
  environment                = var.environment
  subnet_ids                 = module.vpc.private_data_subnet_ids
  security_group_ids         = [module.security.elasticache_security_group_id]
  kms_key_arn                = module.security.kms_key_arn
  node_type                  = "cache.m6g.large"
  num_cache_clusters         = 3 # Primary + 2 Read Replicas
  automatic_failover_enabled = true
  multi_az_enabled           = true
  tags                       = local.tags
}

# 9. Route 53 DNS, Weighted Canary Routing & TLS 1.3 ACM Certificate Management
module "dns_tls" {
  source = "../../modules/dns"

  project_name      = var.project_name
  environment       = var.environment
  domain_name       = var.domain_name
  stable_dns_weight = 100
  canary_dns_weight = 0
  tags              = local.tags
}

# 10. Managed AWS WAFv2 L7 Protection (OWASP Top 10, Bad Bots, Rate Limiting)
module "waf" {
  source = "../../modules/waf"

  project_name      = var.project_name
  environment       = var.environment
  rate_limit_per_ip = 2000
  tags              = local.tags
}


