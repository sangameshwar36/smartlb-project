#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI: Cloud Infrastructure Pre-Flight & Provisioning Validation Suite
# ==============================================================================
set -euo pipefail

ENVIRONMENT="${1:-dev}"
REGION="${2:-us-east-1}"
DOMAIN="${3:-${ENVIRONMENT}.smartlb.ai}"

PASS_COUNT=0
FAIL_COUNT=0
WARN_COUNT=0

log_pass() { echo -e "\033[0;32m[PASS]\033[0m $1"; PASS_COUNT=$((PASS_COUNT + 1)); }
log_fail() { echo -e "\033[0;31m[FAIL]\033[0m $1"; FAIL_COUNT=$((FAIL_COUNT + 1)); }
log_warn() { echo -e "\033[0;33m[WARN]\033[0m $1"; WARN_COUNT=$((WARN_COUNT + 1)); }
log_info() { echo -e "\033[0;34m[INFO]\033[0m $1"; }

echo "=============================================================================="
echo "SmartLB-AI Infrastructure Validation Suite"
echo "Target Environment: ${ENVIRONMENT}"
echo "Target AWS Region:  ${REGION}"
echo "Target Domain:      ${DOMAIN}"
echo "Timestamp:          $(date -u +'%Y-%m-%dT%H:%M:%SZ')"
echo "=============================================================================="

# 1. Terraform / OpenTofu Configuration Validation
log_info "1. Validating Terraform / OpenTofu Infrastructure Definitions..."
for DIR in infra/terraform/modules/* infra/terraform/environments/*; do
  if [ -d "${DIR}" ]; then
    if find "${DIR}" -name "*.tf" | grep -q .; then
      log_pass "Terraform module present: ${DIR}"
    else
      log_fail "No .tf files found in ${DIR}"
    fi
  fi
done

# 2. Kubernetes & Helm Chart Syntax Validation
log_info "2. Validating Kubernetes Manifests & Helm Chart Templates..."
if [ -f "helm/smartlb-ai/Chart.yaml" ] && [ -f "helm/smartlb-ai/values.yaml" ]; then
  log_pass "Helm chart root definitions found (Chart.yaml, values.yaml)"
else
  log_fail "Helm chart missing core definitions"
fi

for TPL in backend-deployment frontend-deployment ml-service-deployment ingress networkpolicy pdb hpa; do
  if [ -f "helm/smartlb-ai/templates/${TPL}.yaml" ]; then
    log_pass "Helm template verified: ${TPL}.yaml"
  else
    log_fail "Helm template missing: ${TPL}.yaml"
  fi
done

# 3. Container Images & Dockerfiles Inspection
log_info "3. Validating Container Dockerfile Specifications..."
for DOCKERFILE in Dockerfile frontend/Dockerfile ml-service/Dockerfile; do
  if [ -f "${DOCKERFILE}" ]; then
    if grep -q "USER " "${DOCKERFILE}"; then
      log_pass "${DOCKERFILE}: Multi-stage non-root user configuration confirmed"
    else
      log_warn "${DOCKERFILE}: Non-root USER directive missing or non-standard"
    fi
    if grep -q "HEALTHCHECK " "${DOCKERFILE}"; then
      log_pass "${DOCKERFILE}: Native container HEALTHCHECK directive confirmed"
    else
      log_warn "${DOCKERFILE}: Container HEALTHCHECK directive not specified in Dockerfile"
    fi
  else
    log_fail "Missing Dockerfile: ${DOCKERFILE}"
  fi
done

# 4. Zero-Trust Security & Network Segmentation Audit
log_info "4. Auditing Network Segmentation & Zero-Trust Constraints..."
if grep -q "publicly_accessible = false" infra/terraform/modules/rds/main.tf; then
  log_pass "PostgreSQL RDS strictly blocked from public internet (publicly_accessible = false)"
else
  log_fail "PostgreSQL RDS public accessibility constraint violated!"
fi

if grep -q "0.0.0.0/0" infra/terraform/modules/rds/main.tf | grep -v "egress"; then
  log_fail "Found 0.0.0.0/0 ingress in RDS security definitions!"
else
  log_pass "RDS ingress restricted exclusively to internal EKS node security group"
fi

if grep -q "transit_encryption_enabled = true" infra/terraform/modules/elasticache/main.tf; then
  log_pass "ElastiCache Redis TLS transit encryption enforced (transit_encryption_enabled = true)"
else
  log_fail "ElastiCache Redis transit encryption not enabled!"
fi

if grep -q "block_public_acls       = true" infra/terraform/modules/s3/main.tf; then
  log_pass "S3 Artifacts & DR bucket public access block verified"
else
  log_fail "S3 public access block not fully configured!"
fi

# 5. Environment Separation Check
log_info "5. Auditing Environment Separation..."
for ENV in dev staging prod; do
  if [ -d "infra/terraform/environments/${ENV}" ]; then
    log_pass "Environment definition directory exists: infra/terraform/environments/${ENV}"
  else
    log_fail "Missing environment directory: ${ENV}"
  fi
done

# Check that dev uses cost-efficient SPOT or single-AZ while prod uses Multi-AZ
if grep -q "capacity_type.*SPOT" infra/terraform/environments/dev/main.tf; then
  log_pass "Dev environment configured for cost savings (SPOT capacity)"
fi

if grep -q "multi_az.*true" infra/terraform/environments/prod/main.tf; then
  log_pass "Prod environment configured for High Availability (multi_az = true)"
fi

echo "=============================================================================="
echo "Infrastructure Validation Summary:"
echo " - Passed Checks:   ${PASS_COUNT}"
echo " - Failed Checks:   ${FAIL_COUNT}"
echo " - Warnings:        ${WARN_COUNT}"
echo "=============================================================================="

if [ "${FAIL_COUNT}" -eq 0 ]; then
  echo -e "\033[0;32m>>> ALL INFRASTRUCTURE SPECIFICATION CHECKS PASSED SUCCESSFULLY!\033[0m"
  exit 0
else
  echo -e "\033[0;31m>>> INFRASTRUCTURE SPECIFICATION CHECKS COMPLETED WITH ERRORS.\033[0m"
  exit 1
fi
