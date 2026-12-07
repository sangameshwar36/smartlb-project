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

  # Remote state template (Configured when initializing S3 state bucket and DynamoDB locking table)
  # backend "s3" {
  #   bucket         = "smartlb-ai-terraform-state-dev"
  #   key            = "dev/terraform.tfstate"
  #   region         = "us-east-1"
  #   dynamodb_table = "smartlb-ai-terraform-locks-dev"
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
      Owner       = "DevOps"
      CostCenter  = "Engineering-Dev"
    }
  }
}

locals {
  tags = {
    Project     = var.project_name
    Environment = var.environment
  }
}

# 1. Cost-optimized VPC with Single NAT Gateway
module "vpc" {
  source = "../../modules/vpc"

  project_name              = var.project_name
  environment               = var.environment
  vpc_cidr                  = "10.10.0.0/16"
  availability_zones        = ["${var.aws_region}a", "${var.aws_region}b"]
  public_subnet_cidrs       = ["10.10.1.0/24", "10.10.2.0/24"]
  private_app_subnet_cidrs   = ["10.10.10.0/24", "10.10.11.0/24"]
  private_data_subnet_cidrs  = ["10.10.20.0/24", "10.10.21.0/24"]
  single_nat_gateway        = true # Cost savings for development
  tags                      = local.tags
}

# 2. Security Groups & Encryption
module "security" {
  source = "../../modules/security"

  project_name = var.project_name
  environment  = var.environment
  vpc_id       = module.vpc.vpc_id
  vpc_cidr     = module.vpc.vpc_cidr
  tags         = local.tags
}

# 3. ECR Repositories
module "ecr" {
  source = "../../modules/ecr"

  project_name = var.project_name
  environment  = var.environment
  kms_key_arn  = module.security.kms_key_arn
  tags         = local.tags
}

# 4. S3 Artifacts and DR Bucket
module "s3" {
  source = "../../modules/s3"

  project_name = var.project_name
  environment  = var.environment
  kms_key_arn  = module.security.kms_key_arn
  tags         = local.tags
}

# 5. EKS Cluster (Spot Instances for Dev Cost Optimization)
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

  instance_types   = ["t3.medium", "t3a.medium"]
  desired_capacity = 2
  min_capacity     = 1
  max_capacity     = 3
  capacity_type    = "SPOT" # Up to 70% cost reduction in dev
  tags             = local.tags
}

# 6. IAM Roles & IRSA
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

# 7. Single-AZ PostgreSQL (Dev Sizing)
module "rds" {
  source = "../../modules/rds"

  project_name            = var.project_name
  environment             = var.environment
  subnet_ids              = module.vpc.private_data_subnet_ids
  security_group_ids      = [module.security.rds_security_group_id]
  kms_key_arn             = module.security.kms_key_arn
  instance_class          = "db.t4g.micro"
  allocated_storage       = 20
  multi_az                = false # Single AZ for dev
  deletion_protection     = false
  backup_retention_period = 3
  tags                    = local.tags
}

# 8. Single-Node Redis (Dev Sizing)
module "elasticache" {
  source = "../../modules/elasticache"

  project_name               = var.project_name
  environment                = var.environment
  subnet_ids                 = module.vpc.private_data_subnet_ids
  security_group_ids         = [module.security.elasticache_security_group_id]
  kms_key_arn                = module.security.kms_key_arn
  node_type                  = "cache.t4g.micro"
  num_cache_clusters         = 1
  automatic_failover_enabled = false
  multi_az_enabled           = false
  tags                       = local.tags
}

