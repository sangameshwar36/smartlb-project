output "vpc_id" {
  value = module.vpc.vpc_id
}

output "eks_cluster_name" {
  value = module.eks.cluster_name
}

output "eks_cluster_endpoint" {
  value = module.eks.cluster_endpoint
}

output "ecr_repository_urls" {
  value = module.ecr.repository_urls
}

output "rds_endpoint" {
  value = module.rds.db_instance_endpoint
}

output "redis_endpoint" {
  value = module.elasticache.primary_endpoint_address
}

output "s3_bucket" {
  value = module.s3.bucket_id
}

output "route53_zone_id" {
  value = module.dns_tls.zone_id
}

output "acm_certificate_arn" {
  value = module.dns_tls.certificate_arn
}

output "waf_web_acl_arn" {
  description = "ARN of the AWS WAFv2 Web ACL for ALB attachment"
  value       = module.waf.web_acl_arn
}

output "waf_web_acl_id" {
  description = "ID of the AWS WAFv2 Web ACL"
  value       = module.waf.web_acl_id
}


