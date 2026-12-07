#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI: Production Container Build & Tagging Automation
# ==============================================================================
set -euo pipefail

# Configuration and release parameters
ENVIRONMENT="${1:-dev}"
VERSION_TAG="${2:-$(git describe --tags --always 2>/dev/null || echo "v1.0.0")}"
GIT_COMMIT="${3:-$(git rev-parse --short HEAD 2>/dev/null || echo "local")}"
TIMESTAMP="$(date +%Y%m%d%H%M%S)"

# Release identifiers (never solely rely on 'latest')
RELEASE_TAG="${VERSION_TAG}-${GIT_COMMIT}"
ENV_RELEASE_TAG="${ENVIRONMENT}-${RELEASE_TAG}"

REGISTRY_PREFIX="${SMARTLB_ECR_REGISTRY:-smartlb-local}"

echo "=============================================================================="
echo "SmartLB-AI Container Image Build Pipeline"
echo "Environment: ${ENVIRONMENT}"
echo "Release Tag: ${RELEASE_TAG}"
echo "Immutable Tag: ${ENV_RELEASE_TAG}"
echo "Registry:    ${REGISTRY_PREFIX}"
echo "=============================================================================="

# 1. Build Spring Boot Backend Image
echo ">>> Building SmartLB-AI Backend image..."
docker build \
  --file Dockerfile \
  --build-arg BUILD_DATE="$(date -u +'%Y-%m-%dT%H:%M:%SZ')" \
  --build-arg VCS_REF="${GIT_COMMIT}" \
  --build-arg VERSION="${VERSION_TAG}" \
  --tag "${REGISTRY_PREFIX}/backend:${RELEASE_TAG}" \
  --tag "${REGISTRY_PREFIX}/backend:${ENV_RELEASE_TAG}" \
  --tag "${REGISTRY_PREFIX}/backend:${ENVIRONMENT}-latest" \
  .

# 2. Build React Frontend Image
echo ">>> Building SmartLB-AI Frontend image..."
docker build \
  --file frontend/Dockerfile \
  --build-arg VITE_APP_VERSION="${VERSION_TAG}" \
  --build-arg VITE_BUILD_TIME="${TIMESTAMP}" \
  --tag "${REGISTRY_PREFIX}/frontend:${RELEASE_TAG}" \
  --tag "${REGISTRY_PREFIX}/frontend:${ENV_RELEASE_TAG}" \
  --tag "${REGISTRY_PREFIX}/frontend:${ENVIRONMENT}-latest" \
  frontend/

# 3. Build Python ML Forecasting Service Image
echo ">>> Building SmartLB-AI ML Service image..."
docker build \
  --file ml-service/Dockerfile \
  --build-arg MODEL_VERSION="1.0.0" \
  --tag "${REGISTRY_PREFIX}/ml-service:${RELEASE_TAG}" \
  --tag "${REGISTRY_PREFIX}/ml-service:${ENV_RELEASE_TAG}" \
  --tag "${REGISTRY_PREFIX}/ml-service:${ENVIRONMENT}-latest" \
  ml-service/

echo "=============================================================================="
echo "Successfully built and tagged all SmartLB-AI images:"
echo " - ${REGISTRY_PREFIX}/backend:${ENV_RELEASE_TAG}"
echo " - ${REGISTRY_PREFIX}/frontend:${ENV_RELEASE_TAG}"
echo " - ${REGISTRY_PREFIX}/ml-service:${ENV_RELEASE_TAG}"
echo "=============================================================================="

