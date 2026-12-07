#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI: Authenticate and Push Container Images to AWS ECR
# ==============================================================================
set -euo pipefail

AWS_REGION="${1:-us-east-1}"
AWS_ACCOUNT_ID="${2:-}"
ENVIRONMENT="${3:-dev}"
TAG="${4:-}"

if [ -z "${AWS_ACCOUNT_ID}" ] || [ -z "${TAG}" ]; then
  echo "Usage: $0 <aws_region> <aws_account_id> <environment> <image_tag>"
  echo "Example: $0 us-east-1 123456789012 dev v1.0.0-a1b2c3d"
  exit 1
fi

ECR_BASE="${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com"

echo ">>> Authenticating Docker with AWS ECR in ${AWS_REGION}..."
aws ecr get-login-password --region "${AWS_REGION}" | docker login --username AWS --password-stdin "${ECR_BASE}"

for SERVICE in backend frontend ml-service; do
  LOCAL_IMG="smartlb-local/${SERVICE}:${TAG}"
  REMOTE_IMG="${ECR_BASE}/smartlb-ai/${ENVIRONMENT}/${SERVICE}:${TAG}"

  echo ">>> Tagging ${LOCAL_IMG} -> ${REMOTE_IMG}"
  docker tag "${LOCAL_IMG}" "${REMOTE_IMG}"

  echo ">>> Pushing ${REMOTE_IMG} to ECR..."
  docker push "${REMOTE_IMG}"
done

echo ">>> All images successfully pushed to AWS ECR!"

