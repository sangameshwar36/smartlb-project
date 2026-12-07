# ==============================================================================
# Managed Route 53 DNS, Weighted Canary Routing & Automated ACM Verification
# ==============================================================================

locals {
  full_domain = var.environment == "prod" ? var.domain_name : "${var.environment}.${var.domain_name}"
}

# 1. Public Route 53 Hosted Zone
resource "aws_route53_zone" "primary" {
  name          = var.domain_name
  comment       = "Managed SmartLB-AI Production DNS Zone with Canary & Failover Routing"
  force_destroy = var.environment != "prod"

  tags = merge(var.tags, {
    Name = "${var.project_name}-${var.environment}-hosted-zone"
  })
}

# 2. ACM TLS 1.3 Certificate with Wildcard and Platform Subdomains
resource "aws_acm_certificate" "cert" {
  domain_name               = locals.full_domain
  subject_alternative_names = [
    "*.${locals.full_domain}",
    "app.${locals.full_domain}",
    "api.${locals.full_domain}"
  ]
  validation_method = "DNS"

  lifecycle {
    create_before_destroy = true
  }

  tags = merge(var.tags, {
    Name       = "${var.project_name}-${var.environment}-acm-cert"
    Compliance = "PCI-DSS-TLS13"
  })
}

# 3. Automated DNS Validation Records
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

# 4. Route 53 Active Health Check for Failover Routing
resource "aws_route53_health_check" "primary_alb" {
  fqdn              = var.primary_alb_dns_name != "" ? var.primary_alb_dns_name : "primary-alb.smartlb.ai"
  port              = 443
  type              = "HTTPS"
  resource_path     = "/actuator/health"
  failure_threshold = "3"
  request_interval  = "10"

  tags = merge(var.tags, {
    Name = "${var.project_name}-${var.environment}-primary-alb-health"
  })
}

# 5. Weighted Canary DNS Routing Policy: Stable Release Record
resource "aws_route53_record" "stable_weighted" {
  count   = var.primary_alb_dns_name != "" ? 1 : 0
  zone_id = aws_route53_zone.primary.zone_id
  name    = locals.full_domain
  type    = "A"

  weighted_routing_policy {
    weight = var.stable_dns_weight
  }
  set_identifier = "${var.environment}-stable"

  alias {
    name                   = var.primary_alb_dns_name
    zone_id                = var.primary_alb_zone_id
    evaluate_target_health = true
  }
}

# 6. Weighted Canary DNS Routing Policy: Canary Release Record
resource "aws_route53_record" "canary_weighted" {
  count   = (var.canary_alb_dns_name != "" && var.canary_dns_weight > 0) ? 1 : 0
  zone_id = aws_route53_zone.primary.zone_id
  name    = locals.full_domain
  type    = "A"

  weighted_routing_policy {
    weight = var.canary_dns_weight
  }
  set_identifier = "${var.environment}-canary"

  alias {
    name                   = var.canary_alb_dns_name
    zone_id                = var.canary_alb_zone_id
    evaluate_target_health = true
  }
}

# 7. Disaster Recovery Active/Passive Failover Records
resource "aws_route53_record" "primary_failover" {
  count   = var.primary_alb_dns_name != "" ? 1 : 0
  zone_id = aws_route53_zone.primary.zone_id
  name    = "dr.${locals.full_domain}"
  type    = "A"

  failover_routing_policy {
    type = "PRIMARY"
  }
  set_identifier  = "${var.environment}-dr-primary"
  health_check_id = aws_route53_health_check.primary_alb.id

  alias {
    name                   = var.primary_alb_dns_name
    zone_id                = var.primary_alb_zone_id
    evaluate_target_health = true
  }
}

resource "aws_route53_record" "secondary_failover" {
  count   = var.secondary_alb_dns_name != "" ? 1 : 0
  zone_id = aws_route53_zone.primary.zone_id
  name    = "dr.${locals.full_domain}"
  type    = "A"

  failover_routing_policy {
    type = "SECONDARY"
  }
  set_identifier = "${var.environment}-dr-secondary"

  alias {
    name                   = var.secondary_alb_dns_name
    zone_id                = var.secondary_alb_zone_id
    evaluate_target_health = true
  }
}
