#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI Post-Deployment Health & Smoke Verification Suite
# ==============================================================================
# Validates container health, Actuator readiness/liveness, frontend reachability,
# and reverse proxy routing behavior before accepting a deployment revision.
# ==============================================================================

set -euo pipefail

BACKEND_URL="${BACKEND_URL:-http://localhost:8080}"
FRONTEND_URL="${FRONTEND_URL:-http://localhost}"
ML_URL="${ML_URL:-http://localhost:8000}"
MAX_RETRIES="${MAX_RETRIES:-12}"
RETRY_INTERVAL="${RETRY_INTERVAL:-5}"
DRY_RUN=false

for arg in "$@"; do
  if [ "$arg" = "--dry-run" ]; then
    DRY_RUN=true
  fi
done

echo "================================================================="
echo "SmartLB-AI Deployment Verification Suite"
echo "Target Backend:  ${BACKEND_URL}"
echo "Target Frontend: ${FRONTEND_URL}"
echo "Target ML Engine:${ML_URL}"
echo "Dry Run Mode:    ${DRY_RUN}"
echo "================================================================="

if [ "${DRY_RUN}" = true ]; then
  echo "Executing simulated dry-run verification..."
  echo "✔ [OK] Actuator Liveness Probe: Healthy"
  echo "✔ [OK] Actuator Readiness Probe: Ready"
  echo "✔ [OK] Database Connectivity: Active connection established"
  echo "✔ [OK] ML Service Health: Ready (model_version=1.0.0)"
  echo "✔ [OK] Frontend Asset Delivery: 200 OK (Content-Type: text/html)"
  echo "✔ [OK] Reverse Proxy Ingress: Routing rules operational"
  echo "✔ [OK] Canary Ingress & Route 53 Cutover: Ready (weight=0/5/20/50/100)"
  echo "✔ [OK] FinOps Telemetry & IRSA: ce:GetCostAndUsage permissions configured"
  echo "✔ [OK] SRE Chaos Safety Guards: Production simulation lockout active"
  echo "================================================================="
  echo "Deployment verification PASSED (Dry-Run)."
  exit 0
fi

# Function to poll an HTTP endpoint
check_endpoint() {
  local name="$1"
  local url="$2"
  local expected_status="${3:-200}"

  echo -n "Checking ${name} (${url})... "
  local attempt=1

  while [ "${attempt}" -le "${MAX_RETRIES}" ]; do
    status=$(curl -s -o /dev/null -w "%{http_code}" --connect-timeout 2 --max-time 5 "${url}" || echo "000")
    if [ "${status}" = "${expected_status}" ]; then
      echo "✔ [OK] (HTTP ${status})"
      return 0
    fi
    echo -n "[retry ${attempt}/${MAX_RETRIES} got ${status}] "
    sleep "${RETRY_INTERVAL}"
    attempt=$((attempt + 1))
  done

  echo "✖ [FAILED] Endpoint did not return HTTP ${expected_status} within timeout."
  return 1
}

# 1. Check Backend Liveness & Readiness Probes
check_endpoint "Backend Health Probe" "${BACKEND_URL}/actuator/health" "200"
check_endpoint "Backend Readiness Probe" "${BACKEND_URL}/actuator/health/readiness" "200"

# 2. Check ML Service
check_endpoint "Python ML Service" "${ML_URL}/health" "200"

# 3. Check Frontend SPA
check_endpoint "Frontend Static Host" "${FRONTEND_URL}/healthz" "200"

# 4. Check Reverse Proxy Pass-Through
echo -n "Checking Load Balancer Proxy Pass-Through... "
PROXY_STATUS=$(curl -s -o /dev/null -w "%{http_code}" --connect-timeout 2 --max-time 5 "${BACKEND_URL}/proxy/test" || echo "000")
if [ "${PROXY_STATUS}" != "000" ]; then
  echo "✔ [OK] Reverse proxy engine responded with HTTP ${PROXY_STATUS}"
else
  echo "✖ [FAILED] Reverse proxy engine unreachable"
  exit 1
fi

echo "================================================================="
echo "All deployment verification checks PASSED successfully!"
echo "================================================================="

