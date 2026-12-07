locals {
  full_domain = var.environment == "prod" ? var.domain_name : "${var.environment}.${var.domain_name}"
}

# Public Route 53 Hosted Zone
resource "aws_route53_zone" "primary" {
  name = var.domain_name
  tags = var.tags
}

# ACM TLS 1.3 Certificate with Subject Alternative Names (SANs)
resource "aws_acm_certificate" "cert" {
  domain_name               = locals.full_domain
  subject_alternative_names = ["*.${locals.full_domain}"]
  validation_method         = "DNS"

  lifecycle {
    create_before_destroy = true
  }

  tags = merge(var.tags, {
    Name = "${var.project_name}-${var.environment}-cert"
  })
}

# Automated DNS Validation Record in Route 53
resource "aws_route53_record" "cert_validation" {
  for_each = {
    for dvo in aws_acm_certificate.cert.domain_validation_options : dvo.domain_name => {
      name   = dvo.resource_record_name
      record = dvo.resource_record_value
      type   = dvo.resource_record_type
    }
  }

  allow_overwrite = true
  name            = each.value.name
  records         = [each.value.record]
  ttl             = 60
  type            = each.value.type
  zone_id         = aws_route53_zone.primary.zone_id
}

resource "aws_acm_certificate_validation" "cert_valid" {
  certificate_arn         = aws_acm_certificate.cert.arn
  validation_record_fqdns = [for record in aws_route53_record.cert_validation : record.fqdn]
}

# Alias record pointing traffic to Public Application Load Balancer
resource "aws_route53_record" "alb_alias" {
  count   = var.alb_dns_name != "" ? 1 : 0
  zone_id = aws_route53_zone.primary.zone_id
  name    = locals.full_domain
  type    = "A"

  alias {
    name                   = var.alb_dns_name
    zone_id                = var.alb_zone_id
    evaluate_target_health = true
  }
}

