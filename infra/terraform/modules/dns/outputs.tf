output "zone_id" {
  description = "Route 53 hosted zone ID"
  value       = aws_route53_zone.primary.zone_id
}

output "zone_name" {
  description = "Route 53 hosted zone domain name"
  value       = aws_route53_zone.primary.name
}

output "name_servers" {
  description = "Route 53 authoritative name servers"
  value       = aws_route53_zone.primary.name_servers
}

output "certificate_arn" {
  description = "ARN of validated ACM TLS 1.3 certificate"
  value       = aws_acm_certificate.cert.arn
}

output "certificate_domain_validation_options" {
  description = "ACM certificate domain validation options"
  value       = aws_acm_certificate.cert.domain_validation_options
}
