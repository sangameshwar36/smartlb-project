# SOC 2 & ISO 27001 Security Monitoring, Compliance & Threat Detection
# Implements continuous threat detection (GuardDuty), immutable audit trails (CloudTrail), and configuration governance (AWS Config).

# 1. AWS GuardDuty Threat Detection
resource "aws_guardduty_detector" "main" {
  enable                       = true
  finding_publishing_frequency = "FIFTEEN_MINUTES"

  datasources {
    s3_logs {
      enable = true
    }
    kubernetes {
      audit_logs {
        enable = true
      }
    }
    malware_protection {
      scan_ec2_instance_with_findings {
        ebs_volumes {
          enable = true
        }
      }
    }
  }

  tags = merge(var.tags, {
    Name       = "${var.project_name}-${var.environment}-guardduty"
    Compliance = "SOC2-CC7.1"
  })
}

# 2. S3 Bucket for Immutable CloudTrail Audit Logs
resource "aws_s3_bucket" "cloudtrail_logs" {
  bucket        = "${var.project_name}-${var.environment}-audit-trail"
  force_destroy = var.environment != "prod"

  tags = merge(var.tags, {
    Name       = "${var.project_name}-${var.environment}-audit-trail"
    Compliance = "SOC2-CC6.8"
  })
}

# 2b. CloudWatch Log Retention & Observability OpenTelemetry Export
resource "aws_cloudwatch_log_group" "otel_collector_logs" {
  name              = "/aws/smartlb/${var.environment}/otel-collector"
  retention_in_days = 90

  tags = merge(var.tags, {
    Name       = "${var.project_name}-${var.environment}-otel-collector-logs"
    Compliance = "SOC2-CC7.2"
  })
}

resource "aws_cloudwatch_log_group" "proxy_access_logs" {
  name              = "/aws/smartlb/${var.environment}/proxy-access"
  retention_in_days = 90

  tags = merge(var.tags, {
    Name       = "${var.project_name}-${var.environment}-proxy-access-logs"
    Compliance = "SOC2-CC7.2"
  })
}

resource "aws_s3_bucket_public_access_block" "cloudtrail_block" {
  bucket = aws_s3_bucket.cloudtrail_logs.id

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_server_side_encryption_configuration" "cloudtrail_enc" {
  bucket = aws_s3_bucket.cloudtrail_logs.id

  rule {
    apply_server_side_encryption_by_default {
      kms_master_key_id = aws_kms_key.main.arn
      sse_algorithm     = "aws:kms"
    }
  }
}

data "aws_caller_identity" "current" {}

resource "aws_s3_bucket_policy" "cloudtrail_policy" {
  bucket = aws_s3_bucket.cloudtrail_logs.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "AWSCloudTrailAclCheck"
        Effect = "Allow"
        Principal = {
          Service = "cloudtrail.amazonaws.com"
        }
        Action   = "s3:GetBucketAcl"
        Resource = aws_s3_bucket.cloudtrail_logs.arn
      },
      {
        Sid    = "AWSCloudTrailWrite"
        Effect = "Allow"
        Principal = {
          Service = "cloudtrail.amazonaws.com"
        }
        Action   = "s3:PutObject"
        Resource = "${aws_s3_bucket.cloudtrail_logs.arn}/prefix/AWSLogs/${data.aws_caller_identity.current.account_id}/*"
        Condition = {
          StringEquals = {
            "s3:x-amz-acl" = "bucket-owner-full-control"
          }
        }
      }
    ]
  })
}

# 3. AWS CloudTrail Audit Trail
resource "aws_cloudtrail" "main" {
  name                          = "${var.project_name}-${var.environment}-trail"
  s3_bucket_name                = aws_s3_bucket.cloudtrail_logs.id
  s3_key_prefix                 = "prefix"
  include_global_service_events = true
  is_multi_region_trail         = true
  enable_log_file_validation    = true
  kms_key_id                    = aws_kms_key.main.arn

  depends_on = [aws_s3_bucket_policy.cloudtrail_policy]

  tags = merge(var.tags, {
    Name       = "${var.project_name}-${var.environment}-trail"
    Compliance = "SOC2-CC6.8"
  })
}

# 4. AWS Config Recorder for Continuous Compliance
resource "aws_iam_role" "config_role" {
  name = "${var.project_name}-${var.environment}-config-role"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Action = "sts:AssumeRole"
      Effect = "Allow"
      Principal = {
        Service = "config.amazonaws.com"
      }
    }]
  })

  tags = var.tags
}

resource "aws_iam_role_policy_attachment" "config_policy" {
  role       = aws_iam_role.config_role.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWS_ConfigRole"
}

resource "aws_config_configuration_recorder" "main" {
  name     = "${var.project_name}-${var.environment}-config-recorder"
  role_arn = aws_iam_role.config_role.arn

  recording_group {
    all_supported                 = true
    include_global_resource_types = true
  }
}
