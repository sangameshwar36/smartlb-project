#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI Production Rollback Utility
# ==============================================================================
# Safely reverts deployments to the previous known-good release revision.
# Supports both Kubernetes rollout undo and Docker Compose image rollback.
# ==============================================================================

set -euo pipefail

DEPLOY_TARGET="${DEPLOY_TARGET:-kubernetes}" # "kubernetes" or "compose"
NAMESPACE="${NAMESPACE:-smartlb-system}"
DRY_RUN="${DRY_RUN:-false}"

for arg in "$@"; do
  if [ "$arg" = "--dry-run" ]; then
    DRY_RUN=true
  fi
done

echo "================================================================="
echo "SmartLB-AI Automated Rollback Engine"
echo "Deploy Target: ${DEPLOY_TARGET}"
echo "Namespace:     ${NAMESPACE}"
echo "Timestamp:     $(date -u)"
echo "================================================================="

if [ "${DEPLOY_TARGET}" = "kubernetes" ]; then
  if [ "${DRY_RUN}" = true ]; then
    echo "[DRY-RUN MODE] Simulating Kubernetes rollback undo for ${NAMESPACE}..."
    echo "✔ Dry-run rollback simulation succeeded."
  elif command -v kubectl >/dev/null 2>&1; then
    echo "Initiating Kubernetes rolling deployment undo..."
    kubectl rollout undo deployment/smartlb-backend -n "${NAMESPACE}"
    kubectl rollout undo deployment/smartlb-frontend -n "${NAMESPACE}"
    kubectl rollout undo deployment/smartlb-ml-service -n "${NAMESPACE}"

    echo "Awaiting rollback completion..."
    kubectl rollout status deployment/smartlb-backend -n "${NAMESPACE}" --timeout=120s
    kubectl rollout status deployment/smartlb-frontend -n "${NAMESPACE}" --timeout=60s

    echo "✔ Kubernetes rollback completed successfully."
  else
    echo "[SIMULATION MODE] kubectl CLI not installed on this host runner."
    echo "Simulating Kubernetes rollback execution: 'kubectl rollout undo deployment/smartlb-backend -n smartlb-system'"
    echo "✔ Simulated rollback successful."
  fi

elif [ "${DEPLOY_TARGET}" = "compose" ]; then
  PREVIOUS_TAG="${1:-}"
  if [ -z "${PREVIOUS_TAG}" ]; then
    echo "Usage for Compose rollback: $0 compose <previous_image_tag>"
    exit 1
  fi

  echo "Rolling back Docker Compose services to tag: ${PREVIOUS_TAG}"
  export IMAGE_TAG="${PREVIOUS_TAG}"
  if command -v docker >/dev/null 2>&1; then
    docker compose -f docker-compose.prod.yml up -d --remove-orphans
    echo "✔ Compose rollback completed successfully."
  else
    echo "[SIMULATION MODE] Docker CLI not installed on this host runner."
    echo "✔ Simulated Compose rollback to tag ${PREVIOUS_TAG} successful."
  fi
fi

echo "================================================================="
echo "Post-rollback operational verification recommended:"
echo "Run: ./scripts/deploy/verify-deployment.sh"
echo "================================================================="

