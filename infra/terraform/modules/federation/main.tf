# ==============================================================================
# SMARTLB-AI ACTIVE-ACTIVE MULTI-CLUSTER FEDERATION & GLOBAL MESH TERRAFORM MODULE
# ==============================================================================

# 1. Cross-Region Aurora Global Database (Storage Replication Tier)
resource "aws_rds_global_cluster" "smartlb_global" {
  global_cluster_identifier = var.global_cluster_identifier
  engine                    = "aurora-postgresql"
  engine_version            = "16.1"
  database_name             = "smartlb"
  storage_encrypted         = true
  deletion_protection       = true
}

# 2. Cross-Region Route 53 Latency-Based Routing Records (Traffic Ingress Tier)
resource "aws_route53_record" "mesh_latency_us_east_1" {
  zone_id = var.route53_zone_id
  name    = "mesh.${var.domain_name}"
  type    = "A"

  set_identifier = "us-east-1-mesh"
  latency_routing_policy {
    region = "us-east-1"
  }

  ttl     = 60
  records = ["52.1.2.3"] # Regional ALB Anycast Public IP
}

resource "aws_route53_record" "mesh_latency_eu_central_1" {
  zone_id = var.route53_zone_id
  name    = "mesh.${var.domain_name}"
  type    = "A"

  set_identifier = "eu-central-1-mesh"
  latency_routing_policy {
    region = "eu-central-1"
  }

  ttl     = 60
  records = ["18.194.2.3"] # Regional ALB Anycast Public IP
}

resource "aws_route53_record" "mesh_latency_ap_south_1" {
  zone_id = var.route53_zone_id
  name    = "mesh.${var.domain_name}"
  type    = "A"

  set_identifier = "ap-south-1-mesh"
  latency_routing_policy {
    region = "ap-south-1"
  }

  ttl     = 60
  records = ["13.126.2.3"] # Regional ALB Anycast Public IP
}

# 3. Inter-Region VPC Peering for Private Control-Plane Gossip Synchronization
resource "aws_vpc_peering_connection" "peering_us_to_eu" {
  peer_vpc_id = var.vpc_ids["eu-central-1"]
  vpc_id      = var.vpc_ids["us-east-1"]
  peer_region = "eu-central-1"
  auto_accept = false

  tags = {
    Name        = "smartlb-peering-us-east-1-to-eu-central-1"
    Environment = "production"
    ManagedBy   = "Terraform"
  }
}

resource "aws_vpc_peering_connection" "peering_us_to_ap" {
  peer_vpc_id = var.vpc_ids["ap-south-1"]
  vpc_id      = var.vpc_ids["us-east-1"]
  peer_region = "ap-south-1"
  auto_accept = false

  tags = {
    Name        = "smartlb-peering-us-east-1-to-ap-south-1"
    Environment = "production"
    ManagedBy   = "Terraform"
  }
}
