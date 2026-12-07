resource "random_id" "bucket_suffix" {
  byte_length = 4
}

resource "aws_s3_bucket" "backups" {
  bucket        = "${var.project_name}-${var.environment}-artifacts-${random_id.bucket_suffix.hex}"
  force_destroy = var.environment != "prod"

  tags = merge(var.tags, {
    Name    = "${var.project_name}-${var.environment}-artifacts"
    Purpose = "DR-Backups-and-Audit-Exports"
  })
}

# 1. Strict Public Access Block (Absolute requirement)
resource "aws_s3_bucket_public_access_block" "block_public" {
  bucket = aws_s3_bucket.backups.id

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

# 2. Versioning for immutability and ransomware protection
resource "aws_s3_bucket_versioning" "versioning" {
  bucket = aws_s3_bucket.backups.id
  versioning_configuration {
    status = "Enabled"
  }
}

# 3. KMS Server-side Encryption
resource "aws_s3_bucket_server_side_encryption_configuration" "kms_enc" {
  bucket = aws_s3_bucket.backups.id

  rule {
    apply_server_side_encryption_by_default {
      kms_master_key_id = var.kms_key_arn
      sse_algorithm     = "aws:kms"
    }
    bucket_key_enabled = true
  }
}

# 4. FinOps Lifecycle Rules: Tier old snapshots and audit logs to archive storage
resource "aws_s3_bucket_lifecycle_configuration" "lifecycle" {
  bucket = aws_s3_bucket.backups.id

  rule {
    id     = "archive-and-prune-snapshots"
    status = "Enabled"

    filter {
      prefix = "backups/"
    }

    transition {
      days          = 30
      storage_class = "STANDARD_IA"
    }

    transition {
      days          = 90
      storage_class = "GLACIER"
    }

    expiration {
      days = 365
    }

    noncurrent_version_expiration {
      noncurrent_days = 60
    }
  }

  rule {
    id     = "audit-reports-compliance"
    status = "Enabled"

    filter {
      prefix = "compliance-reports/"
    }

    transition {
      days          = 90
      storage_class = "GLACIER"
    }

    expiration {
      days = 730 # 2-year retention for SOC2 / ISO compliance
    }
  }
}

