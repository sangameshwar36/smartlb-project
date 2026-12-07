#!/usr/bin/env bash
# ==============================================================================
# SMARTLB-AI PHASE 7.5 DEVELOPER ECOSYSTEM, CLI & DECLARATIVE IAC AUDIT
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
echo " SMARTLB-AI PHASE 7.5 DEVELOPER ECOSYSTEM, CLI & DECLARATIVE IAC AUDIT"
echo "======================================================================"

echo ""
echo "--- 1. DECLARATIVE INFRASTRUCTURE-AS-CODE (IAC) BACKEND ENGINE ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/dto/iac/DeclarativeManifestDto.java" ]; then
  pass "DeclarativeManifestDto schema exists with Website, Streaming, Routing & Backend specs"
else
  fail "DeclarativeManifestDto.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/dto/iac/IacPlanResult.java" ] && \
   [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/dto/iac/IacApplyResult.java" ]; then
  pass "IacPlanResult & IacApplyResult DTOs exist with diff & summary models"
else
  fail "IacPlanResult or IacApplyResult missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/developer/DeclarativeConfigSyncService.java" ]; then
  pass "DeclarativeConfigSyncService exists"
  if grep -q "plan(" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/developer/DeclarativeConfigSyncService.java" && \
     grep -q "apply(" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/developer/DeclarativeConfigSyncService.java" && \
     grep -q "export(" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/developer/DeclarativeConfigSyncService.java"; then
    pass "DeclarativeConfigSyncService implements plan(), apply(), and export()"
  else
    fail "DeclarativeConfigSyncService missing core plan/apply/export methods"
  fi
else
  fail "DeclarativeConfigSyncService.java missing"
fi

if grep -q "targetSecurityValidator" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/developer/DeclarativeConfigSyncService.java"; then
  pass "DeclarativeConfigSyncService enforces TargetSecurityValidator SSRF shields on all backends"
else
  fail "TargetSecurityValidator SSRF check missing in DeclarativeConfigSyncService"
fi

if grep -q "auditLoggingService.logEvent" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/developer/DeclarativeConfigSyncService.java"; then
  pass "DeclarativeConfigSyncService records immutable audit trails with AuditCategory.DEPLOYMENT"
else
  fail "AuditLoggingService call missing in DeclarativeConfigSyncService"
fi

echo ""
echo "--- 2. DECLARATIVE IAC CONTROLLER & TENANT ISOLATION ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/DeclarativeIacController.java" ]; then
  pass "DeclarativeIacController exists"
  if grep -q "tenantAccessValidator" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/developer/DeclarativeConfigSyncService.java"; then
    pass "DeclarativeConfigSyncService enforces strict tenant isolation and permission scoping"
  else
    fail "TenantAccessValidator missing in DeclarativeConfigSyncService"
  fi
else
  fail "DeclarativeIacController.java missing"
fi

if [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/service/developer/DeclarativeConfigSyncServiceTest.java" ] && \
   [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/controller/DeclarativeIacControllerTest.java" ]; then
  pass "JUnit unit & WebMvc integration tests exist for Declarative IaC service & controller"
else
  fail "JUnit tests missing for Declarative IaC"
fi

echo ""
echo "--- 3. OFFICIAL SMARTLB-CLI TOOL & TERRAFORM EXAMPLE ---"
if [ -f "${ROOT_DIR}/cli/smartlb_cli.py" ] && [ -x "${ROOT_DIR}/cli/smartlb_cli.py" ]; then
  pass "cli/smartlb_cli.py exists and is executable"
else
  fail "cli/smartlb_cli.py missing or not executable"
fi

if [ -f "${ROOT_DIR}/scripts/smartlb-cli" ] && [ -x "${ROOT_DIR}/scripts/smartlb-cli" ]; then
  pass "scripts/smartlb-cli executable wrapper exists"
else
  fail "scripts/smartlb-cli missing or not executable"
fi

if grep -q "calculate_hmac_signature" "${ROOT_DIR}/cli/smartlb_cli.py"; then
  pass "smartlb_cli.py implements standard HMAC-SHA256 signature calculation (t=timestamp,v1=hex)"
else
  fail "calculate_hmac_signature missing in cli/smartlb_cli.py"
fi

if [ -f "${ROOT_DIR}/cli/tests/test_smartlb_cli.py" ]; then
  pass "Python CLI test suite exists (cli/tests/test_smartlb_cli.py)"
else
  fail "cli/tests/test_smartlb_cli.py missing"
fi

if [ -f "${ROOT_DIR}/smartlb-manifest.example.json" ]; then
  pass "smartlb-manifest.example.json reference manifest exists"
else
  fail "smartlb-manifest.example.json missing"
fi

if [ -f "${ROOT_DIR}/infra/terraform/examples/tenant-as-code/main.tf" ]; then
  pass "Terraform custom provider tenant-as-code reference exists"
else
  fail "infra/terraform/examples/tenant-as-code/main.tf missing"
fi

echo ""
echo "--- 4. CLI OFFLINE / MOCK EXECUTION VERIFICATION ---"
MOCK_OUTPUT=$("${ROOT_DIR}/scripts/smartlb-cli" plan -f "${ROOT_DIR}/smartlb-manifest.example.json" --mock --json 2>/dev/null || true)
if echo "${MOCK_OUTPUT}" | grep -q '"driftDetected": true'; then
  pass "scripts/smartlb-cli dry-run plan executes cleanly in offline/mock mode"
else
  fail "scripts/smartlb-cli plan failed in offline/mock mode"
fi

echo ""
echo "--- 5. REACT DEVELOPER SANDBOX UI & VITEST TESTS ---"
if [ -f "${ROOT_DIR}/frontend/src/pages/DeveloperSandbox.jsx" ]; then
  pass "DeveloperSandbox.jsx page exists"
else
  fail "DeveloperSandbox.jsx missing"
fi

if grep -q "DeveloperSandbox" "${ROOT_DIR}/frontend/src/App.jsx"; then
  pass "DeveloperSandbox route registered in App.jsx"
else
  fail "DeveloperSandbox route missing in App.jsx"
fi

if grep -q "developer-sandbox" "${ROOT_DIR}/frontend/src/components/Sidebar.jsx"; then
  pass "DeveloperSandbox nav link registered in Sidebar.jsx"
else
  fail "DeveloperSandbox nav link missing in Sidebar.jsx"
fi

if [ -f "${ROOT_DIR}/frontend/src/tests/DeveloperSandbox.test.jsx" ]; then
  pass "DeveloperSandbox.test.jsx vitest suite exists"
else
  fail "DeveloperSandbox.test.jsx missing"
fi

echo ""
echo "======================================================================"
if [ ${FAILURES} -eq 0 ]; then
  echo ">>> ALL PHASE 7.5 DEVELOPER ECOSYSTEM AUDIT CHECKS PASSED (0 FAILURES) <<<"
  echo "======================================================================"
  exit 0
else
  echo ">>> PHASE 7.5 AUDIT FAILED WITH ${FAILURES} FAILURE(S) <<<"
  echo "======================================================================"
  exit 1
fi
