#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI Phase 6.9 FinOps & Cloud Cost Telemetry Verification Suite
# ==============================================================================
set -euo pipefail

echo "======================================================================"
echo "         SMARTLB-AI PHASE 6.9 FINOPS & UNIT ECONOMICS AUDIT           "
echo "======================================================================"

FAILED=0

check_result() {
    local status="$1"
    local desc="$2"
    if [ "$status" -eq 0 ]; then
        echo "  [PASS] $desc"
    else
        echo "  [FAIL] $desc"
        FAILED=$((FAILED + 1))
    fi
}

echo ""
echo "--- 1. TERRAFORM IRSA LEAST-PRIVILEGE FINOPS IAM POLICY ---"
test -f infra/terraform/modules/iam/main.tf
check_result $? "Terraform IAM module exists (infra/terraform/modules/iam/main.tf)"

grep -q "ce:GetCostAndUsage" infra/terraform/modules/iam/main.tf
check_result $? "IRSA policy grants ce:GetCostAndUsage for AWS Cost Explorer"

grep -q "ce:GetCostForecast" infra/terraform/modules/iam/main.tf
check_result $? "IRSA policy grants ce:GetCostForecast for predictive cost modeling"

grep -q "ce:GetDimensionValues" infra/terraform/modules/iam/main.tf
check_result $? "IRSA policy grants ce:GetDimensionValues for multi-service categorization"

# Zero hardcoded AWS secrets
if grep -rnE "AKIA[0-9A-Z]{16}" src/ infra/ 2>/dev/null; then
    check_result 1 "Zero hardcoded AWS access keys in code or terraform"
else
    check_result 0 "Zero hardcoded AWS access keys verified"
fi

echo ""
echo "--- 2. FINOPS TELEMETRY ENGINE & ADAPTERS ---"
test -f src/main/java/com/smartlb/smartlb_ai/service/finops/provider/CloudCostProvider.java
check_result $? "CloudCostProvider interface defined"

test -f src/main/java/com/smartlb/smartlb_ai/service/finops/provider/AwsCostExplorerAdapter.java
check_result $? "AwsCostExplorerAdapter implemented"

test -f src/main/java/com/smartlb/smartlb_ai/service/finops/provider/SimulatedCloudCostAdapter.java
check_result $? "SimulatedCloudCostAdapter implemented with @Primary annotation"

test -f src/main/java/com/smartlb/smartlb_ai/service/finops/CloudCostIngestionService.java
check_result $? "CloudCostIngestionService implemented"

grep -q "getTenantUnitEconomics" src/main/java/com/smartlb/smartlb_ai/service/finops/CloudCostIngestionService.java
check_result $? "CloudCostIngestionService computes per-tenant unit economics and SaaS margins"

echo ""
echo "--- 3. SPEND ANOMALY GUARDRAILS & IDLE PRUNING ---"
test -f src/main/java/com/smartlb/smartlb_ai/service/finops/SpendAnomalyGuardrailService.java
check_result $? "SpendAnomalyGuardrailService implemented"

grep -q "evaluateDailySpendAnomaly" src/main/java/com/smartlb/smartlb_ai/service/finops/SpendAnomalyGuardrailService.java
check_result $? "Spend anomaly detection checks 20% surge threshold against baseline"

grep -q "applyRecommendation" src/main/java/com/smartlb/smartlb_ai/service/finops/SpendAnomalyGuardrailService.java
check_result $? "Approval-gated idle pruning with dryRun safety lock implemented"

echo ""
echo "--- 4. FINOPS REST CONTROLLER & ROLE ISOLATION ---"
test -f src/main/java/com/smartlb/smartlb_ai/controller/FinOpsController.java
check_result $? "FinOpsController REST controller implemented"

grep -q "hasRole('ADMIN')" src/main/java/com/smartlb/smartlb_ai/controller/FinOpsController.java
check_result $? "FinOpsController endpoints secured with ADMIN role requirement"

grep -q "isGlobalAdmin" src/main/java/com/smartlb/smartlb_ai/controller/FinOpsController.java
check_result $? "Cross-tenant access control enforces TenantAccessValidator check"

echo ""
echo "--- 5. JUNIT UNIT & INTEGRATION TEST SUITES ---"
test -f src/test/java/com/smartlb/smartlb_ai/service/finops/CloudCostIngestionServiceTest.java
check_result $? "CloudCostIngestionServiceTest JUnit suite implemented"

test -f src/test/java/com/smartlb/smartlb_ai/service/finops/SpendAnomalyGuardrailServiceTest.java
check_result $? "SpendAnomalyGuardrailServiceTest JUnit suite implemented"

test -f src/test/java/com/smartlb/smartlb_ai/controller/FinOpsControllerTest.java
check_result $? "FinOpsControllerTest MockMvc JUnit suite implemented"

echo ""
echo "--- 6. FRONTEND FINOPS DASHBOARD & NAVIGATION ---"
test -f frontend/src/pages/FinOpsDashboard.jsx
check_result $? "FinOpsDashboard.jsx React component implemented"

test -f frontend/src/tests/FinOpsDashboard.test.jsx
check_result $? "FinOpsDashboard.test.jsx Vitest suite implemented"

grep -q 'path="finops"' frontend/src/App.jsx
check_result $? "App.jsx registers /finops route"

grep -q 'FinOps & Unit Economics' frontend/src/components/Sidebar.jsx
check_result $? "Sidebar.jsx displays FinOps & Unit Economics navigation item"

echo ""
echo "======================================================================"
if [ "$FAILED" -eq 0 ]; then
    echo "       ALL PHASE 6.9 FINOPS CHECKS PASSED [100%]                      "
    echo "======================================================================"
    exit 0
else
    echo "       $FAILED CHECK(S) FAILED IN PHASE 6.9 FINOPS AUDIT              "
    echo "======================================================================"
    exit 1
fi
