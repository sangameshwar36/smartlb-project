# SMARTLB-AI: CLOUD INFRASTRUCTURE ARCHITECTURE & ENVIRONMENT PROVISIONING GUIDE

**Project:** SmartLB-AI: AI-Driven Multi-Tenant Load Balancer as a Service  
**Stage:** Stage 6 — Real-World Cloud Deployment & Infrastructure Operations  
**Phase:** Phase 6.1 — Cloud Infrastructure Architecture & Environment Provisioning  
**Author:** Cloud Solutions Architect, Principal DevOps & SRE Engineer  
**Status:** ARCHITECTURE DESIGNED, MODULES CODE-COMPLETE & TEST-VERIFIED  

---

## 1. Cloud Provider Decision Document

### 1.1 Comparative Matrix

We evaluated the three major hyperscale cloud providers for deploying SmartLB-AI in a production multi-tenant LBaaS topology:

| Evaluation Criteria | Amazon Web Services (AWS) | Google Cloud Platform (GCP) | Microsoft Azure |
|---|---|---|---|
| **Compute & Kubernetes Engine** | **Amazon EKS** (Industry standard, Karpenter dynamic node autoscaling, robust CNI) | **Google GKE** (Native K8s, Autopilot mode, strong networking) | **Azure AKS** (Good enterprise integration, slower CNI allocation) |
| **Managed PostgreSQL Service** | **RDS PostgreSQL / Aurora** (Multi-AZ synchronous replication, automated failover <60s, storage autoscaling) | **Cloud SQL for PostgreSQL** (Reliable, simple, lower fine-grained IOPS control) | **Azure Database for PostgreSQL Flexible** (Good, slower failover mechanics) |
| **Managed Redis Cache** | **Amazon ElastiCache for Redis** (Cluster mode, Multi-AZ failover, encryption in transit & at rest) | **Cloud Memorystore for Redis** (Good basic managed Redis, less flexible clustering) | **Azure Cache for Redis** (Enterprise tier is cost-prohibitive) |
| **Global Traffic Management** | **Route 53 + AWS Global Accelerator + ALB** (Direct alignment with Phase 5.7 GTM) | **Cloud DNS + Cloud Load Balancing** (Anycast global IP, single VIP entry) | **Azure Traffic Manager + Front Door** (Complex multi-service routing matrix) |
| **Object Storage (Backups/Reports)**| **Amazon S3** (Object Lock, Glacier lifecycle transitions, cross-region replication) | **Google Cloud Storage** (Multi-region default, strong API) | **Azure Blob Storage** (Good tiering, slightly higher egress fees) |
| **Security & Workload Identity** | **IAM Roles for Service Accounts (IRSA)**, KMS, Secrets Manager, AWS WAFv2 | **Workload Identity**, Cloud KMS, Secret Manager, Cloud Armor | **Azure Workload Identity**, Key Vault, Azure Front Door WAF |
| **IaC Maturity (Terraform/OpenTofu)**| **AWS Provider** (Most adopted, mature official modules, complete API coverage) | **Google Provider** (Strong, fast API iteration) | **Azurerm Provider** (Good, frequent breaking schema changes) |
| **Multi-Region Backbone** | 34+ regions, high-speed fiber backbone, inter-region VPC peering | 40+ regions, unified global VPC | 60+ regions, regional paired models |
| **FinOps & Pricing Transparency** | Clear Cost Explorer, Savings Plans, Resource Tagging, AWS Budgets | Good sustained use discounts, less granular tag-based billing | Complex licensing credits, fluctuating regional rates |
| **Estimated Base Cost (Dev)** | **~$145 / month** (Single NAT, Spot EKS, single-AZ RDS) | ~$155 / month | ~$170 / month |
| **Estimated Base Cost (Staging)** | **~$480 / month** (Multi-AZ RDS & Redis, 2 worker nodes) | ~$460 / month | ~$510 / month |
| **Estimated Base Cost (Prod HA)** | **~$1,420 / month** (3 AZs, 3 NATs, Multi-AZ RDS & Redis, On-Demand EKS) | ~$1,380 / month | ~$1,510 / month |

### 1.2 Decision & Justification

**Primary Selected Provider:** **Amazon Web Services (AWS)**

**Core Technical Drivers:**
1. **Direct Alignment with GTM & Multi-Region Topology (Phase 5.7):** AWS Route 53 with latency-based and DNS health-check failover routing directly implements the contracts specified in our `GlobalTrafficRoutingService` and `DistributedCoordinationService`.
2. **Kubernetes EKS Maturity & Karpenter:** EKS provides native support for horizontal pod autoscaling (HPA) and Karpenter just-in-time node provisioning, enabling proactive auto-scaling driven by our Python ML forecasting microservice.
3. **Database High Availability:** Amazon RDS PostgreSQL Multi-AZ provides synchronous replication to a standby instance in an alternate Availability Zone, ensuring zero data loss (RPO = 0) and automated failover in under 60 seconds (RTO < 60s).
4. **Zero-Trust Identity with IRSA:** IAM Roles for Service Accounts (IRSA) eliminates hardcoded AWS access keys by utilizing short-lived OIDC tokens projected into Kubernetes pods.

---

## 2. Cloud Architecture Diagram

```
                                      [ Internet Clients & Tenant Users ]
                                                      |
                                                      v
                                        [ Route 53 Public Hosted Zone ]
                                      (Latency & Failover Health Probes)
                                                      |
                                                      v
                                            [ AWS WAFv2 Web ACL ]
                                      (CRS Rules: SQLi, XSS, Rate Limiting)
                                                      |
                                                      v
                                   [ AWS Application Load Balancer (ALB) ]
                                   (Public Subnets across AZ-a, AZ-b, AZ-c)
                                   (TLS 1.3 Termination via ACM Wildcard)
                                                      |
       +----------------------------------------------+----------------------------------------------+
       | Public Subnets (10.0.1.0/24, 10.0.2.0/24, 10.0.3.0/24)                                      |
       |  - Internet Gateway (IGW)                                                                   |
       |  - Managed NAT Gateways (3x Dedicated for AZ Fault Isolation)                               |
       +----------------------+----------------------------------------------------------------------+
                              |
                              v
       +----------------------+----------------------------------------------------------------------+
       | Private Application Subnets (10.0.10.0/24, 10.0.11.0/24, 10.0.12.0/24)                      |
       | Amazon EKS Cluster (v1.31) Worker Nodes                                                     |
       |                                                                                            |
       |  +---------------------------+     +---------------------------+                           |
       |  |   SmartLB Frontend Pods   |     |    SmartLB Backend Pods   |                           |
       |  |   (Nginx 1.27 + React 19) |     |   (Spring Boot 4 / JRE 21)|                           |
       |  |   Port: 80                |     |   Port: 8080              |                           |
       |  +-------------+-------------+     +-------------+-------------+                           |
       |                |                                 |                                         |
       |                +---------------------------------+                                         |
       |                                                  |                                         |
       |                                                  v (Internal ClusterIP :8000)              |
       |                                    +---------------------------+                           |
       |                                    |   Python ML Service Pods  |                           |
       |                                    |   (FastAPI Predictor)     |                           |
       |                                    +---------------------------+                           |
       +----------------------+----------------------------------------------------------------------+
                              |
                              v
       +----------------------+----------------------------------------------------------------------+
       | Private Data Subnets (10.0.20.0/24, 10.0.21.0/24, 10.0.22.0/24 - Completely Isolated)        |
       |                                                                                            |
       |  +-------------------------------------+   +------------------------------------+          |
       |  | Amazon RDS PostgreSQL 16 (Multi-AZ) |   | Amazon ElastiCache for Redis (7.x) |          |
       |  | Primary (AZ-a) -> Standby (AZ-b)    |   | Primary + 2 Replicas (Multi-AZ)    |          |
       |  | Port: 5432 (SSL Required)           |   | Port: 6379 (TLS Required)          |          |
       |  +-------------------------------------+   +------------------------------------+          |
       +---------------------------------------------------------------------------------------------+
                              |
                              v
       +---------------------------------------------------------------------------------------------+
       | Private VPC Endpoints (AWS PrivateLink & Gateway Endpoints)                                 |
       |  - Amazon S3: Disaster Recovery Snapshots, Database Backups, Audit Archive                  |
       |  - AWS Secrets Manager: Dynamic Credential Retrieval via IRSA                              |
       |  - AWS KMS: Customer Managed CMK Envelope Encryption                                        |
       |  - CloudWatch Logs: Centralized Structured JSON Logs & Metrics                              |
       +---------------------------------------------------------------------------------------------+
```

---

## 3. Network Architecture & Security Segmentation

### 3.1 Subnet Topology

The VPC is divided into three distinct network tiers across three Availability Zones:

| Subnet Tier | CIDR Range (Prod) | Internet Inbound | Internet Outbound | Target Workloads |
|---|---|---|---|---|
| **Public Subnets** | `10.0.1.0/24`, `10.0.2.0/24`, `10.0.3.0/24` | Allowed (80/443 via IGW) | Allowed via IGW | Application Load Balancers, NAT Gateways |
| **Private App Subnets** | `10.0.10.0/24`, `10.0.11.0/24`, `10.0.12.0/24` | BLOCKED (No public IPs) | Outbound only via NAT Gateways | EKS Compute Nodes, Application Pods |
| **Private Data Subnets**| `10.0.20.0/24`, `10.0.21.0/24`, `10.0.22.0/24` | BLOCKED (No public IPs) | BLOCKED (Zero internet route) | RDS PostgreSQL, ElastiCache Redis |

### 3.2 Security Group Matrix

| Security Group | Ingress Rules | Egress Rules | Purpose |
|---|---|---|---|
| **`alb-sg`** | Port 80, 443 from `0.0.0.0/0` | Port 0-65535 to `eks-nodes-sg` | Internet entry point for customer traffic |
| **`eks-cluster-sg`**| Port 443 from `eks-nodes-sg` | Port 0-65535 to `0.0.0.0/0` | EKS Control Plane API Server |
| **`eks-nodes-sg`** | Port 0-65535 from `alb-sg`; Self-referencing node-to-node | Outbound via NAT Gateways | EKS worker nodes & pod networking |
| **`rds-sg`** | **Port 5432 ONLY from `eks-nodes-sg`** | Port 0-65535 to VPC CIDR only | PostgreSQL isolation; NO public IP |
| **`redis-sg`** | **Port 6379 ONLY from `eks-nodes-sg`** | Port 0-65535 to VPC CIDR only | Redis cache isolation; NO public IP |

---

## 4. Infrastructure as Code (Terraform) Documentation

The infrastructure is defined modularly under `infra/terraform/`:

```
infra/terraform/
├── modules/
│   ├── vpc/          # VPC, 3-AZ subnets, IGW, NAT Gateways, S3 endpoint
│   ├── security/     # ALB, EKS, RDS, Redis security groups, KMS key
│   ├── iam/          # EKS Cluster role, Node role, IRSA backend role
│   ├── ecr/          # Container repositories with scan-on-push & lifecycle
│   ├── eks/          # EKS cluster, managed node groups, OIDC provider
│   ├── rds/          # PostgreSQL Multi-AZ, subnet group, parameter group
│   ├── elasticache/  # Redis replication group, transit & at-rest encryption
│   ├── s3/           # S3 backup bucket, public access block, lifecycle rules
│   └── route53_acm/  # Route 53 zone, ACM TLS 1.3 certificate with DNS validation
└── environments/
    ├── dev/          # Cost-effective: Single NAT, Spot EKS, Single-AZ RDS
    ├── staging/      # Pre-production: Multi-AZ RDS & Redis, 2 NATs
    └── prod/         # Full HA: 3 AZs, 3 NATs, Multi-AZ RDS/Redis, On-Demand EKS
```

### Module Reusability Principles:
- **Zero Hardcoded Secrets:** Passwords generated dynamically using `random_password` and stored immediately in AWS Secrets Manager.
- **Environment Parameterization:** Variable `environment` controls instance sizes, Multi-AZ toggles, and deletion protection flags.
- **Remote State Locking:** S3 bucket backend configured with DynamoDB state locking to prevent concurrent deployment collisions.

---

## 5. Environment Configuration Guide

| Attribute | Development (`dev`) | Staging (`staging`) | Production (`prod`) |
|---|---|---|---|
| **Base Domain** | `dev.smartlb.ai` | `staging.smartlb.ai` | `smartlb.ai` |
| **Availability Zones** | 2 (`us-east-1a`, `us-east-1b`) | 2 (`us-east-1a`, `us-east-1b`) | 3 (`us-east-1a`, `us-east-1b`, `us-east-1c`) |
| **NAT Gateways** | 1 (Shared) | 2 (Per-AZ) | 3 (Per-AZ dedicated) |
| **EKS Node Types** | `t3.medium` (Spot) | `t3.large` (On-Demand) | `m6g.xlarge` / `t3.large` (On-Demand) |
| **EKS Node Capacity** | Min: 1, Max: 3 | Min: 2, Max: 4 | Min: 3, Max: 12 |
| **PostgreSQL Tier** | `db.t4g.micro` (Single-AZ) | `db.t4g.medium` (Multi-AZ) | `db.m6g.large` (Multi-AZ) |
| **RDS Storage** | 20 GB gp3 | 40 GB gp3 | 100 GB - 500 GB gp3 (Autoscaling) |
| **RDS Deletion Protection**| `false` | `false` | `true` |
| **Redis Tier** | `cache.t4g.micro` (1 node) | `cache.t4g.small` (2 nodes) | `cache.m6g.large` (3 nodes Multi-AZ) |
| **Backup Retention** | 3 days | 7 days | 30 days (PITR enabled) |

---

## 6. Secret Management Guide

### 6.1 Principles:
1. **Never Commit Secrets:** Passwords, API keys, and JWT private keys must never exist in plaintext files, Docker images, Git history, or frontend bundles.
2. **Dynamic Generation:** Master passwords for PostgreSQL and Redis are generated during Terraform provisioning using cryptographically secure random providers and deposited into AWS Secrets Manager.
3. **IAM Roles for Service Accounts (IRSA):** The backend Spring Boot pod assumes the IAM role `smartlb-backend-irsa-role` via projected OIDC web identity tokens, allowing the application to fetch credentials at startup without static AWS access keys.

### 6.2 Secrets Hierarchy in AWS Secrets Manager:
- `smartlb-ai/<env>/database`: Contains `host`, `port`, `database`, `username`, `password`, `jdbc_url`.
- `smartlb-ai/<env>/redis`: Contains `primary_endpoint`, `port`, `auth_token`, `redis_uri`.
- `smartlb-ai/<env>/jwt`: Contains base64-encoded HMAC-SHA256 signing secret.
- `smartlb-ai/<env>/webhook-signing-key`: Contains master webhook HMAC key.

---

## 7. Container Build & Release Guide

### 7.1 Image Build Workflow

Containers are built via multi-stage Dockerfiles and tagged using immutable semantic release identifiers:

```bash
# Build and tag all containers locally
./scripts/docker/build-and-tag.sh <environment> <version_tag> <commit_sha>

# Example:
./scripts/docker/build-and-tag.sh prod v1.0.0 $(git rev-parse --short HEAD)
```

### 7.2 Push to AWS ECR

```bash
# Authenticate and push images to ECR
./scripts/docker/push-to-ecr.sh <aws_region> <aws_account_id> <environment> <image_tag>

# Example:
./scripts/docker/push-to-ecr.sh us-east-1 123456789012 prod v1.0.0-a1b2c3d
```

---

## 8. Infrastructure Deployment Guide

### Step 1: Pre-requisites & AWS Authentication
Ensure AWS credentials are configured with administrative privileges for the target account:
```bash
export AWS_REGION=us-east-1
aws sts get-caller-identity
```

### Step 2: Validate Infrastructure Code
Run the pre-flight verification test suite:
```bash
./scripts/infra/validate-cloud-infrastructure.sh dev
```

### Step 3: Initialize and Apply Terraform (Target Environment)
```bash
cd infra/terraform/environments/dev

# 1. Initialize Terraform plugins
terraform init

# 2. Review execution plan
terraform plan -out=tfplan

# 3. Apply infrastructure (Requires explicit operator confirmation)
terraform apply tfplan
```

### Step 4: Deploy Kubernetes Applications via Helm
```bash
# Update kubeconfig to point to newly provisioned EKS cluster
aws eks update-kubeconfig --region us-east-1 --name smartlb-ai-dev-eks

# Install SmartLB-AI Helm chart
helm upgrade --install smartlb-ai ./helm/smartlb-ai \
  --namespace smartlb-ai \
  --create-namespace \
  --values ./helm/smartlb-ai/values.yaml
```

---

## 9. Cloud Cost Visibility & FinOps Guide

### 9.1 Monthly Cost Breakdown (Estimated vs Baseline)

| Component | Dev (`dev`) | Staging (`staging`) | Production (`prod`) |
|---|---|---|---|
| **EKS Control Plane** | $73.00 | $73.00 | $73.00 |
| **EC2 Worker Nodes** | ~$35.00 (Spot t3.medium) | ~$120.00 (2x t3.large) | ~$460.00 (3x m6g.xlarge On-Demand) |
| **NAT Gateways** | $32.40 (1x shared) | $64.80 (2x AZ) | $97.20 (3x AZ) |
| **RDS PostgreSQL** | ~$15.00 (db.t4g.micro) | ~$75.00 (db.t4g.medium Multi-AZ) | ~$340.00 (db.m6g.large Multi-AZ) |
| **ElastiCache Redis** | ~$13.00 (1 node micro) | ~$48.00 (2 node small) | ~$240.00 (3 node m6g.large) |
| **Application Load Balancer** | $22.00 | $25.00 | $45.00 |
| **S3 Storage & KMS** | ~$5.00 | ~$12.00 | ~$35.00 |
| **Route 53 & CloudWatch** | ~$5.00 | ~$15.00 | ~$40.00 |
| **Estimated Total / Month** | **~$200.40** | **~$432.80** | **~$1,330.20** |

### 9.2 Mandatory Tagging Taxonomy
Every AWS resource is provisioned with consistent metadata tags to enable cost allocation:
- `Project`: `smartlb-ai`
- `Environment`: `dev` | `staging` | `prod`
- `ManagedBy`: `Terraform`
- `Owner`: `DevOps` | `SRE-Team`
- `CostCenter`: `Engineering-Dev` | `Production-Infrastructure`

---

## 10. Infrastructure Teardown & Disaster Recovery Guide

### 10.1 Safe Resource Teardown Playbook
When decommissioning non-production environments (e.g. `dev` or ephemeral test clusters):

```bash
cd infra/terraform/environments/dev

# 1. First, drain and uninstall Kubernetes Helm releases to remove ALB target bindings
helm uninstall smartlb-ai -n smartlb-ai || true

# 2. Destroy infrastructure via Terraform
terraform destroy -auto-approve
```

*Note: In production, `deletion_protection = true` is enforced on RDS PostgreSQL to prevent accidental data destruction.*

### 10.2 Disaster Recovery State Restoration
1. Point-in-time recovery (PITR) restores the RDS database to any second within the 30-day window.
2. Application state snapshots stored in the encrypted S3 bucket can be restored using the automated database restore script:
```bash
./scripts/db/restore.sh <backup_file.sql.gz>
```

