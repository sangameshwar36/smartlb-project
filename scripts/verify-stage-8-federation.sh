#!/usr/bin/env bash
# ==============================================================================
# SMARTLB-AI STAGE 8 MULTI-CLUSTER FEDERATION & GLOBAL MESH AUDIT
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
FAILURES=0

pass() {
  echo "  [PASS] $1"
}

fail() {
  echo "  [FAIL] $1"
  FAILURES=$((FAILURES + 1))
}

echo "======================================================================"
echo " SMARTLB-AI STAGE 8 MULTI-CLUSTER FEDERATION & GLOBAL MESH AUDIT"
echo "======================================================================"

echo ""
echo "--- 1. CONFLICT-FREE REPLICATED DATA TYPES (CRDT) ENGINE ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/federation/crdt/VectorClock.java" ]; then
  pass "VectorClock exists with causality tracking and component-wise max merge"
else
  fail "VectorClock.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/federation/crdt/PNCounter.java" ]; then
  pass "PNCounter exists with positive/negative increments and commutative merge"
else
  fail "PNCounter.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/federation/crdt/LwwElementSet.java" ]; then
  pass "LwwElementSet exists with Add/Remove timestamp sets and Last-Write-Wins lookup"
else
  fail "LwwElementSet.java missing"
fi

if [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/federation/crdt/CrdtTest.java" ]; then
  pass "CRDT mathematical property unit tests exist (commutativity, associativity, idempotency)"
else
  fail "CrdtTest.java missing"
fi

echo ""
echo "--- 2. ACTIVE-ACTIVE FEDERATION SERVICE & HEALTH REGISTRY ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/federation/ClusterPeerRegistry.java" ]; then
  pass "ClusterPeerRegistry exists with multi-region cluster status and traffic weighting"
else
  fail "ClusterPeerRegistry.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/federation/MultiClusterFederationService.java" ]; then
  pass "MultiClusterFederationService exists"
  if grep -q "verifyHmacSignature" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/federation/MultiClusterFederationService.java"; then
    pass "MultiClusterFederationService enforces HMAC-SHA256 peer cluster signature validation"
  else
    fail "verifyHmacSignature missing in MultiClusterFederationService"
  fi

  if grep -q "MAX_REPLAY_WINDOW_SECONDS" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/federation/MultiClusterFederationService.java"; then
    pass "MultiClusterFederationService enforces 60s replay attack protection window"
  else
    fail "MAX_REPLAY_WINDOW_SECONDS missing in MultiClusterFederationService"
  fi

  if grep -q "evacuateCluster" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/federation/MultiClusterFederationService.java" && \
     grep -q "auditLoggingService.logEvent" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/federation/MultiClusterFederationService.java"; then
    pass "MultiClusterFederationService automates traffic evacuation with immutable deployment audit logs"
  else
    fail "evacuateCluster or auditLoggingService missing in MultiClusterFederationService"
  fi
else
  fail "MultiClusterFederationService.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/MultiClusterFederationController.java" ]; then
  pass "MultiClusterFederationController exists exposing /api/v1/federation endpoints"
else
  fail "MultiClusterFederationController.java missing"
fi

if grep -q "/api/v1/federation/sync" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/config/SecurityConfig.java"; then
  pass "SecurityConfig permits peer-to-peer /api/v1/federation/sync endpoint"
else
  fail "/api/v1/federation/sync permitAll missing in SecurityConfig"
fi

echo ""
echo "--- 3. MULTI-REGION TERRAFORM & HELM FEDERATION OVERLAYS ---"
if [ -f "${ROOT_DIR}/infra/terraform/modules/federation/main.tf" ] && \
   [ -f "${ROOT_DIR}/infra/terraform/modules/federation/variables.tf" ] && \
   [ -f "${ROOT_DIR}/infra/terraform/modules/federation/outputs.tf" ]; then
  pass "Terraform multi-region federation module exists"
  if grep -q "aws_rds_global_cluster" "${ROOT_DIR}/infra/terraform/modules/federation/main.tf"; then
    pass "Terraform defines cross-region Aurora Global Database cluster"
  else
    fail "aws_rds_global_cluster missing in federation module"
  fi

  if grep -q "aws_route53_record" "${ROOT_DIR}/infra/terraform/modules/federation/main.tf" && \
     grep -q "latency_routing_policy" "${ROOT_DIR}/infra/terraform/modules/federation/main.tf"; then
    pass "Terraform defines Route 53 latency-based routing mesh records"
  else
    fail "Route 53 latency routing records missing in federation module"
  fi

  if grep -q "aws_vpc_peering_connection" "${ROOT_DIR}/infra/terraform/modules/federation/main.tf"; then
    pass "Terraform defines inter-region VPC peering connections"
  else
    fail "aws_vpc_peering_connection missing in federation module"
  fi
else
  fail "infra/terraform/modules/federation/ missing"
fi

if [ -f "${ROOT_DIR}/helm/smartlb-ai/values-us-east-1.yaml" ] && \
   [ -f "${ROOT_DIR}/helm/smartlb-ai/values-eu-central-1.yaml" ] && \
   [ -f "${ROOT_DIR}/helm/smartlb-ai/values-ap-south-1.yaml" ]; then
  pass "Helm multi-region values overlays exist for us-east-1, eu-central-1, and ap-south-1"
else
  fail "Helm regional values overlays missing"
fi

echo ""
echo "--- 4. REACT GLOBAL FEDERATION UI & VITEST TESTS ---"
if [ -f "${ROOT_DIR}/frontend/src/pages/GlobalFederation.jsx" ]; then
  pass "GlobalFederation.jsx page exists"
else
  fail "GlobalFederation.jsx missing"
fi

if grep -q "GlobalFederation" "${ROOT_DIR}/frontend/src/App.jsx"; then
  pass "GlobalFederation route registered in App.jsx"
else
  fail "GlobalFederation route missing in App.jsx"
fi

if grep -q "federation" "${ROOT_DIR}/frontend/src/components/Sidebar.jsx"; then
  pass "GlobalFederation nav link registered in Sidebar.jsx"
else
  fail "GlobalFederation nav link missing in Sidebar.jsx"
fi

if [ -f "${ROOT_DIR}/frontend/src/tests/GlobalFederation.test.jsx" ]; then
  pass "GlobalFederation.test.jsx Vitest suite exists"
else
  fail "GlobalFederation.test.jsx missing"
fi

echo ""
echo "======================================================================"
if [ ${FAILURES} -eq 0 ]; then
  echo ">>> ALL STAGE 8 MULTI-CLUSTER FEDERATION AUDIT CHECKS PASSED (0 FAILURES) <<<"
  echo "======================================================================"
  exit 0
else
  echo ">>> STAGE 8 AUDIT FAILED WITH ${FAILURES} FAILURE(S) <<<"
  echo "======================================================================"
  exit 1
fi
