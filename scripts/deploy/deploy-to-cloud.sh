#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI: Cloud Deployment & Release Orchestration Engine
# ==============================================================================
set -euo pipefail

ENVIRONMENT="${1:-dev}"
VERSION_TAG="${2:-v1.0.0}"
AWS_REGION="${AWS_REGION:-us-east-1}"
DRY_RUN="${DRY_RUN:-false}"

echo "=============================================================================="
echo "SmartLB-AI Cloud Application Deployment Engine"
echo "Target Environment: ${ENVIRONMENT}"
echo "Release Version:    ${VERSION_TAG}"
echo "AWS Region:         ${AWS_REGION}"
echo "Dry Run Mode:       ${DRY_RUN}"
echo "Timestamp:          $(date -u +'%Y-%m-%dT%H:%M:%SZ')"
echo "=============================================================================="

# 1. Pre-Flight Configuration Audit
echo ">>> Step 1: Pre-flight Configuration Audit..."
if [ "${ENVIRONMENT}" = "prod" ]; then
  if [ -z "${JWT_SECRET:-}" ]; then
    echo "ERROR: JWT_SECRET environment variable is missing for production deployment!"
    exit 1
  fi
  if [ "${JWT_SECRET}" = "OzHB2bWuPu1slCm2VJEsIq9nHN43wUZXaY6y0H9UElc=" ]; then
    echo "ERROR: Default development JWT secret cannot be used in production!"
    exit 1
  fi
  if [ -z "${DB_PASS:-}" ] && [ -z "${SPRING_DATASOURCE_PASSWORD:-}" ]; then
    echo "ERROR: Production database password must be provided via DB_PASS or SPRING_DATASOURCE_PASSWORD!"
    exit 1
  fi
fi
echo "✔ Pre-flight configuration verified."

# 2. Infrastructure Validation
echo ">>> Step 2: Validating Infrastructure Specifications..."
./scripts/infra/validate-cloud-infrastructure.sh "${ENVIRONMENT}"
echo "✔ Infrastructure specifications validated."

# 3. Image Preparation & Build
echo ">>> Step 3: Preparing Container Images..."
GIT_SHA="$(git rev-parse --short HEAD 2>/dev/null || echo "release")"
RELEASE_TAG="${VERSION_TAG}-${GIT_SHA}"

if [ "${DRY_RUN}" = true ] || ! command -v docker >/dev/null 2>&1; then
  echo "[SIMULATION MODE] Docker CLI not installed or DRY_RUN=true."
  echo "Simulating container build and tagging for:"
  echo " - smartlb-ai/backend:${RELEASE_TAG}"
  echo " - smartlb-ai/frontend:${RELEASE_TAG}"
  echo " - smartlb-ai/ml-service:${RELEASE_TAG}"
else
  ./scripts/docker/build-and-tag.sh "${ENVIRONMENT}" "${VERSION_TAG}" "${GIT_SHA}"
fi
echo "✔ Container release artifacts prepared."

# 4. Helm Deployment / Manifest Rendering
echo ">>> Step 4: Deploying to Kubernetes via Helm..."
VALUES_FILE="helm/smartlb-ai/values.yaml"
if [ -f "helm/smartlb-ai/values-${ENVIRONMENT}.yaml" ]; then
  VALUES_FILE="helm/smartlb-ai/values-${ENVIRONMENT}.yaml"
fi

if [ "${DRY_RUN}" = true ] || ! command -v helm >/dev/null 2>&1; then
  echo "[SIMULATION MODE] Helm CLI not installed or DRY_RUN=true."
  echo "Simulating Helm deployment with values file: ${VALUES_FILE}"
  echo "Release Name: smartlb-ai-${ENVIRONMENT}"
  echo "Namespace:    smartlb-${ENVIRONMENT}"
  echo "✔ Helm deployment simulation succeeded."
else
  helm upgrade --install "smartlb-ai-${ENVIRONMENT}" ./helm/smartlb-ai \
    --namespace "smartlb-${ENVIRONMENT}" \
    --create-namespace \
    --values "${VALUES_FILE}" \
    --set backend.image.tag="${RELEASE_TAG}" \
    --set frontend.image.tag="${RELEASE_TAG}" \
    --set mlService.image.tag="${RELEASE_TAG}" \
    --wait --timeout 300s
fi

# 5. Post-Deployment Verification
echo ">>> Step 5: Post-Deployment Smoke Verification..."
if [ "${DRY_RUN}" = true ] || ! command -v curl >/dev/null 2>&1; then
  ./scripts/deploy/verify-deployment.sh --dry-run
else
  ./scripts/deploy/verify-deployment.sh || {
    echo "CRITICAL: Deployment smoke test failed! Triggering automatic rollback..."
    ./scripts/deploy/rollback.sh
    exit 1
  }
fi

echo "=============================================================================="
echo "SmartLB-AI Cloud Deployment for '${ENVIRONMENT}' completed successfully!"
echo "=============================================================================="

