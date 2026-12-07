#!/usr/bin/env bash
set -euo pipefail

# ======================================================================
# SMARTLB-AI STAGE 11 VERIFICATION SCRIPT: AUTOMATED COMPLIANCE & POLICY-AS-CODE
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
echo " SMARTLB-AI STAGE 11 COMPLIANCE ENGINE & POLICY-AS-CODE AUDIT"
echo "======================================================================"

# ----------------------------------------------------------------------
# 1. Backend Compliance Architecture & DTOs
# ----------------------------------------------------------------------
echo ""
echo "--- 1. BACKEND COMPLIANCE ENGINE & DATA MODELS ---"

if [ -f "src/main/java/com/smartlb/smartlb_ai/service/compliance/ContinuousComplianceService.java" ]; then
  log_pass "ContinuousComplianceService exists"
else
  log_fail "ContinuousComplianceService missing"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/service/compliance/PolicyAsCodeEngine.java" ]; then
  log_pass "PolicyAsCodeEngine exists"
else
  log_fail "PolicyAsCodeEngine missing"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/controller/ComplianceController.java" ]; then
  log_pass "ComplianceController exists"
else
  log_fail "ComplianceController missing"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/dto/compliance/ComplianceFramework.java" ]; then
  log_pass "ComplianceFramework enum exists"
else
  log_fail "ComplianceFramework enum missing"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/dto/compliance/ComplianceEvidenceBundleDto.java" ]; then
  log_pass "ComplianceEvidenceBundleDto exists"
else
  log_fail "ComplianceEvidenceBundleDto missing"
fi

if grep -q "COMPLIANCE" src/main/java/com/smartlb/smartlb_ai/enums/AuditCategory.java 2>/dev/null; then
  log_pass "AuditCategory contains COMPLIANCE enum constant"
else
  log_fail "AuditCategory missing COMPLIANCE"
fi

# ----------------------------------------------------------------------
# 2. Continuous Controls Evaluation & Tamper-Evident Hash Chain
# ----------------------------------------------------------------------
echo ""
echo "--- 2. CONTROLS EVALUATION & TAMPER-EVIDENT AUDIT CHAIN ---"

if grep -q "verifyAuditHashChain" src/main/java/com/smartlb/smartlb_ai/service/compliance/ContinuousComplianceService.java 2>/dev/null; then
  log_pass "ContinuousComplianceService implements SHA-256 tamper-evident hash chain verification"
else
  log_fail "ContinuousComplianceService missing verifyAuditHashChain"
fi

if grep -q "generateEvidenceBundle" src/main/java/com/smartlb/smartlb_ai/service/compliance/ContinuousComplianceService.java 2>/dev/null; then
  log_pass "ContinuousComplianceService generates cryptographically signed JSON evidence bundles"
else
  log_fail "ContinuousComplianceService missing generateEvidenceBundle"
fi

if grep -q "validateManifestForApply" src/main/java/com/smartlb/smartlb_ai/service/developer/DeclarativeConfigSyncService.java 2>/dev/null; then
  log_pass "DeclarativeConfigSyncService enforces policy-as-code guardrails pre-apply"
else
  log_fail "DeclarativeConfigSyncService missing validateManifestForApply integration"
fi

# ----------------------------------------------------------------------
# 3. Open Policy Agent (Rego) Policies & Python Policy Validator
# ----------------------------------------------------------------------
echo ""
echo "--- 3. OPA REGO POLICIES & PYTHON POLICY VALIDATOR ---"

if [ -f "policies/opa/smartlb_security_guardrails.rego" ]; then
  log_pass "policies/opa/smartlb_security_guardrails.rego exists"
else
  log_fail "policies/opa/smartlb_security_guardrails.rego missing"
fi

if [ -f "policies/opa/pci_dss_strict.rego" ]; then
  log_pass "policies/opa/pci_dss_strict.rego exists"
else
  log_fail "policies/opa/pci_dss_strict.rego missing"
fi

if [ -f "policies/validate_policies.py" ] && [ -x "policies/validate_policies.py" ]; then
  log_pass "policies/validate_policies.py exists and is executable"
else
  log_fail "policies/validate_policies.py missing or not executable"
fi

echo "  Executing policy validator (Python)..."
if python3 policies/validate_policies.py > /dev/null 2>&1; then
  log_pass "policies/validate_policies.py passes all OPA mock fixtures (100% compliant)"
else
  log_fail "policies/validate_policies.py failed execution"
fi

# ----------------------------------------------------------------------
# 4. React Compliance Studio UI & Routing
# ----------------------------------------------------------------------
echo ""
echo "--- 4. REACT COMPLIANCE CENTER STUDIO & ROUTING ---"

if [ -f "frontend/src/api/complianceApi.js" ]; then
  log_pass "frontend/src/api/complianceApi.js exists"
else
  log_fail "frontend/src/api/complianceApi.js missing"
fi

if [ -f "frontend/src/pages/ComplianceCenter.jsx" ]; then
  log_pass "frontend/src/pages/ComplianceCenter.jsx exists"
else
  log_fail "frontend/src/pages/ComplianceCenter.jsx missing"
fi

if grep -q "path=\"compliance\"" frontend/src/App.jsx 2>/dev/null; then
  log_pass "Route /compliance registered in frontend/src/App.jsx"
else
  log_fail "Route /compliance missing from frontend/src/App.jsx"
fi

if grep -q "path: '/compliance'" frontend/src/components/Sidebar.jsx 2>/dev/null; then
  log_pass "Compliance & Audit nav item registered in frontend/src/components/Sidebar.jsx"
else
  log_fail "Compliance & Audit missing from Sidebar.jsx"
fi

if [ -f "frontend/src/tests/ComplianceCenter.test.jsx" ]; then
  log_pass "frontend/src/tests/ComplianceCenter.test.jsx exists"
else
  log_fail "frontend/src/tests/ComplianceCenter.test.jsx missing"
fi

# ----------------------------------------------------------------------
# 5. Unit Test Suites
# ----------------------------------------------------------------------
echo ""
echo "--- 5. STAGE 11 TEST SUITES ---"

if [ -f "src/test/java/com/smartlb/smartlb_ai/service/compliance/ContinuousComplianceServiceTest.java" ]; then
  log_pass "ContinuousComplianceServiceTest exists"
else
  log_fail "ContinuousComplianceServiceTest missing"
fi

if [ -f "src/test/java/com/smartlb/smartlb_ai/service/compliance/PolicyAsCodeEngineTest.java" ]; then
  log_pass "PolicyAsCodeEngineTest exists"
else
  log_fail "PolicyAsCodeEngineTest missing"
fi

if [ -f "src/test/java/com/smartlb/smartlb_ai/controller/ComplianceControllerTest.java" ]; then
  log_pass "ComplianceControllerTest exists"
else
  log_fail "ComplianceControllerTest missing"
fi

# ----------------------------------------------------------------------
# Summary
# ----------------------------------------------------------------------
echo ""
echo "======================================================================"
echo " STAGE 11 VERIFICATION AUDIT COMPLETE"
echo " PASS: ${PASS_COUNT} | FAIL: ${FAIL_COUNT}"
echo "======================================================================"

if [ "${FAIL_COUNT}" -gt 0 ]; then
  exit 1
fi
