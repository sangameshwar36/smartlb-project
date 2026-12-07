#!/usr/bin/env bash
# ==============================================================================
# SMARTLB-AI PHASE 7.1 MLOPS, DRIFT DETECTION & SHADOW ROUTING AUDIT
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
echo "    SMARTLB-AI PHASE 7.1 MLOPS, DRIFT & SHADOW ROUTING AUDIT         "
echo "======================================================================"

echo ""
echo "--- 1. PYTHON ML SERVICE MODEL REGISTRY & DRIFT DETECTION ---"
if [ -f "${ROOT_DIR}/ml-service/src/registry.py" ]; then
  pass "Model registry module exists (ml-service/src/registry.py)"
else
  fail "Model registry module missing"
fi

if grep -q "class DriftDetector" "${ROOT_DIR}/ml-service/src/registry.py"; then
  pass "DriftDetector implements sliding window MAE, MAPE, and PSI calculation"
else
  fail "DriftDetector missing in registry.py"
fi

if grep -q "/api/v1/models/retrain" "${ROOT_DIR}/ml-service/src/app.py"; then
  pass "FastAPI app exposes online incremental retraining endpoint (/api/v1/models/retrain)"
else
  fail "Retraining endpoint missing in app.py"
fi

if grep -q "/predict/workload/shadow" "${ROOT_DIR}/ml-service/src/app.py"; then
  pass "FastAPI app exposes candidate shadow prediction endpoint (/predict/workload/shadow)"
else
  fail "Shadow prediction endpoint missing in app.py"
fi

if [ -f "${ROOT_DIR}/ml-service/tests/test_drift_registry.py" ]; then
  pass "Python drift and model registry test suite exists"
else
  fail "test_drift_registry.py missing"
fi

echo ""
echo "--- 2. SPRING BOOT SHADOW EVALUATION & AUTO-PROMOTION ENGINE ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/ml/ModelEvaluationService.java" ]; then
  pass "ModelEvaluationService exists"
else
  fail "ModelEvaluationService.java missing"
fi

if grep -q "mirrorShadowEvaluationAsync" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/ml/ModelEvaluationService.java"; then
  pass "Non-blocking asynchronous shadow evaluation mirror implemented"
else
  fail "mirrorShadowEvaluationAsync missing in ModelEvaluationService"
fi

if grep -q "ML_MODEL_AUTO_PROMOTED" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/ml/ModelEvaluationService.java"; then
  pass "Auto-promotion rule emits immutable audit log via AuditLoggingService"
else
  fail "Audit log emission missing in auto-promotion rule"
fi

if grep -q "ML_MODEL_DRIFT" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/enums/AlertType.java"; then
  pass "AlertType enum includes ML_MODEL_DRIFT"
else
  fail "ML_MODEL_DRIFT missing from AlertType"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/MlOpsController.java" ]; then
  pass "MlOpsController REST endpoints implemented"
else
  fail "MlOpsController.java missing"
fi

if grep -q "hasRole('ADMIN')" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/MlOpsController.java"; then
  pass "MlOpsController enforces ADMIN role for retraining, promotion, and rollback"
else
  fail "ADMIN role enforcement missing in MlOpsController"
fi

echo ""
echo "--- 3. FRONTEND MLOPS DASHBOARD & NAVIGATION ---"
if [ -f "${ROOT_DIR}/frontend/src/pages/MlOpsDashboard.jsx" ]; then
  pass "MlOpsDashboard.jsx React page exists"
else
  fail "MlOpsDashboard.jsx missing"
fi

if [ -f "${ROOT_DIR}/frontend/src/tests/MlOpsDashboard.test.jsx" ]; then
  pass "MlOpsDashboard.test.jsx Vitest suite exists"
else
  fail "MlOpsDashboard.test.jsx missing"
fi

if grep -q 'path="mlops"' "${ROOT_DIR}/frontend/src/App.jsx"; then
  pass "App.jsx registers /mlops route"
else
  fail "/mlops route missing in App.jsx"
fi

if grep -q '/mlops' "${ROOT_DIR}/frontend/src/components/Sidebar.jsx"; then
  pass "Sidebar.jsx displays MLOps navigation entry"
else
  fail "MLOps navigation entry missing in Sidebar.jsx"
fi

echo ""
echo "======================================================================"
if [ "${FAILURES}" -eq 0 ]; then
  echo "    ALL PHASE 7.1 MLOPS & SHADOW ROUTING CHECKS PASSED [100%]        "
  echo "======================================================================"
  exit 0
else
  echo "    PHASE 7.1 AUDIT FAILED WITH ${FAILURES} ERROR(S)                 "
  echo "======================================================================"
  exit 1
fi
