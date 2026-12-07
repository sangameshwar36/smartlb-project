locals {
  repositories = [
    "backend",
    "frontend",
    "ml-service"
  ]
}

resource "aws_ecr_repository" "repos" {
  for_each             = toset(locals.repositories)
  name                 = "${var.project_name}/${var.environment}/${each.value}"
  image_tag_mutability = "IMMUTABLE"

  image_scanning_configuration {
    scan_on_push = true
  }

  encryption_configuration {
    encryption_type = var.kms_key_arn != "" ? "KMS" : "AES256"
    kms_key         = var.kms_key_arn != "" ? var.kms_key_arn : null
  }

  tags = merge(var.tags, {
    Name    = "${var.project_name}-${var.environment}-${each.value}-ecr"
    Service = each.value
  })
}

# Lifecycle policy: Expire untagged intermediate layers after 7 days; retain last 30 tagged releases
resource "aws_ecr_lifecycle_policy" "repo_policy" {
  for_each   = aws_ecr_repository.repos
  repository = each.value.name

  policy = jsonencode({
    rules = [
      {
        rulePriority = 1
        description  = "Expire untagged images older than 7 days"
        selection = {
          tagStatus   = "untagged"
          countType   = "sinceImagePushed"
          countUnit   = "days"
          countNumber = 7
        }
        action = {
          type = "expire"
        }
      },
      {
        rulePriority = 2
        description  = "Retain last 30 tagged production releases"
        selection = {
          tagStatus     = "tagged"
          tagPrefixList = ["v", "release-", "prod-"]
          countType     = "imageCountMoreThan"
          countNumber   = 30
        }
        action = {
          type = "expire"
        }
      }
    ]
  })
}

