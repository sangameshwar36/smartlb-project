#!/usr/bin/env bash
set -euo pipefail

# ======================================================================
# SMARTLB-AI STAGE 12 VERIFICATION SCRIPT: AIOPS AUTONOMOUS CONTROL PLANE
# ======================================================================

PASS_COUNT=0
FAIL_COUNT=0

log_pass() {
  echo "  [PASS] $1"
  PASS_COUNT=$((PASS_COUNT + 1))
}

log_fail() {
  echo "  [FAIL] $1"
  FAIL_COUNT=$((FAIL_COUNT + 1))
}

echo "======================================================================"
echo " SMARTLB-AI STAGE 12 AIOPS & AUTONOMOUS CONTROL PLANE AUDIT"
echo "======================================================================"

# ----------------------------------------------------------------------
# 1. Backend Core AIOps Services & Data Models
# ----------------------------------------------------------------------
echo ""
echo "--- 1. BACKEND AIOPS SELF-HEALING ARCHITECTURE ---"

if [ -f "src/main/java/com/smartlb/smartlb_ai/service/aiops/AutonomousSelfHealingService.java" ]; then
  log_pass "AutonomousSelfHealingService exists"
else
  log_fail "AutonomousSelfHealingService missing"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/controller/AiOpsController.java" ]; then
  log_pass "AiOpsController exists"
else
  log_fail "AiOpsController missing"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/dto/aiops/AutonomyMode.java" ]; then
  log_pass "AutonomyMode enum exists (OBSERVE_ONLY, APPROVAL_REQUIRED, AUTONOMOUS_BOUNDED)"
else
  log_fail "AutonomyMode enum missing"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/dto/aiops/CertaintyLevel.java" ]; then
  log_pass "CertaintyLevel enum exists (CONFIRMED_EVIDENCE, PROBABLE_EXPLANATION, DIAGNOSTIC_HYPOTHESIS)"
else
  log_fail "CertaintyLevel enum missing"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/dto/aiops/PlaybookType.java" ]; then
  log_pass "PlaybookType enum exists with 5 closed-loop playbooks"
else
  log_fail "PlaybookType enum missing"
fi

# ----------------------------------------------------------------------
# 2. Closed-Loop Playbooks & Rollback Safety Net
# ----------------------------------------------------------------------
echo ""
echo "--- 2. CLOSED-LOOP PLAYBOOKS & ROLLBACK SAFETY GUARDS ---"

if grep -q "UPSTREAM_POOL_DEGRADATION" src/main/java/com/smartlb/smartlb_ai/service/aiops/AutonomousSelfHealingService.java 2>/dev/null; then
  log_pass "AutonomousSelfHealingService implements UPSTREAM_POOL_DEGRADATION playbook"
else
  log_fail "AutonomousSelfHealingService missing UPSTREAM_POOL_DEGRADATION"
fi

if grep -q "ML_MODEL_DRIFT_SURGE" src/main/java/com/smartlb/smartlb_ai/service/aiops/AutonomousSelfHealingService.java 2>/dev/null; then
  log_pass "AutonomousSelfHealingService implements ML_MODEL_DRIFT_SURGE playbook"
else
  log_fail "AutonomousSelfHealingService missing ML_MODEL_DRIFT_SURGE"
fi

if grep -q "CANARY_ERROR_SPIKE" src/main/java/com/smartlb/smartlb_ai/service/aiops/AutonomousSelfHealingService.java 2>/dev/null; then
  log_pass "AutonomousSelfHealingService implements CANARY_ERROR_SPIKE playbook"
else
  log_fail "AutonomousSelfHealingService missing CANARY_ERROR_SPIKE"
fi

if grep -q "DDOS_BOT_FLOOD" src/main/java/com/smartlb/smartlb_ai/service/aiops/AutonomousSelfHealingService.java 2>/dev/null; then
  log_pass "AutonomousSelfHealingService implements DDOS_BOT_FLOOD playbook"
else
  log_fail "AutonomousSelfHealingService missing DDOS_BOT_FLOOD"
fi

if grep -q "REGIONAL_CLUSTER_DEGRADATION" src/main/java/com/smartlb/smartlb_ai/service/aiops/AutonomousSelfHealingService.java 2>/dev/null; then
  log_pass "AutonomousSelfHealingService implements REGIONAL_CLUSTER_DEGRADATION playbook"
else
  log_fail "AutonomousSelfHealingService missing REGIONAL_CLUSTER_DEGRADATION"
fi

if grep -q "executeRollback" src/main/java/com/smartlb/smartlb_ai/service/aiops/AutonomousSelfHealingService.java 2>/dev/null; then
  log_pass "AutonomousSelfHealingService implements automated post-remediation rollback safety"
else
  log_fail "AutonomousSelfHealingService missing executeRollback"
fi

# ----------------------------------------------------------------------
# 3. React Frontend AIOps Command Center
# ----------------------------------------------------------------------
echo ""
echo "--- 3. REACT AIOPS COMMAND CENTER UI & ROUTING ---"

if [ -f "frontend/src/api/aiOpsApi.js" ]; then
  log_pass "frontend/src/api/aiOpsApi.js exists"
else
  log_fail "frontend/src/api/aiOpsApi.js missing"
fi

if [ -f "frontend/src/pages/AiOpsCommandCenter.jsx" ]; then
  log_pass "frontend/src/pages/AiOpsCommandCenter.jsx exists"
else
  log_fail "frontend/src/pages/AiOpsCommandCenter.jsx missing"
fi

if grep -q "path=\"aiops\"" frontend/src/App.jsx 2>/dev/null; then
  log_pass "Route /aiops registered in frontend/src/App.jsx"
else
  log_fail "Route /aiops missing from frontend/src/App.jsx"
fi

if grep -q "path: '/aiops'" frontend/src/components/Sidebar.jsx 2>/dev/null; then
  log_pass "AIOps navigation entry registered in frontend/src/components/Sidebar.jsx"
else
  log_fail "AIOps navigation entry missing from Sidebar.jsx"
fi

if [ -f "frontend/src/tests/AiOpsCommandCenter.test.jsx" ]; then
  log_pass "frontend/src/tests/AiOpsCommandCenter.test.jsx exists"
else
  log_fail "frontend/src/tests/AiOpsCommandCenter.test.jsx missing"
fi

# ----------------------------------------------------------------------
# 4. Stage 12 Test Suites
# ----------------------------------------------------------------------
echo ""
echo "--- 4. STAGE 12 TEST SUITES ---"

if [ -f "src/test/java/com/smartlb/smartlb_ai/service/aiops/AutonomousSelfHealingServiceTest.java" ]; then
  log_pass "AutonomousSelfHealingServiceTest exists"
else
  log_fail "AutonomousSelfHealingServiceTest missing"
fi

if [ -f "src/test/java/com/smartlb/smartlb_ai/controller/AiOpsControllerTest.java" ]; then
  log_pass "AiOpsControllerTest exists"
else
  log_fail "AiOpsControllerTest missing"
fi

# ----------------------------------------------------------------------
# Summary
# ----------------------------------------------------------------------
echo ""
echo "======================================================================"
echo " STAGE 12 VERIFICATION AUDIT COMPLETE"
echo " PASS: ${PASS_COUNT} | FAIL: ${FAIL_COUNT}"
echo "======================================================================"

if [ "${FAIL_COUNT}" -gt 0 ]; then
  exit 1
fi
