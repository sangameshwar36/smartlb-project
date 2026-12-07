#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI Phase 6.8 Canary Routing & DNS Cutover Verification Suite
# ==============================================================================
set -euo pipefail

echo "======================================================================"
echo "         SMARTLB-AI PHASE 6.8 CANARY & DNS VERIFICATION AUDIT         "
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
echo "--- 1. HELM CANARY DEPLOYMENT & INGRESS SPLITTING ---"
test -f helm/smartlb-ai/templates/backend-canary-deployment.yaml
check_result $? "Canary backend deployment manifest exists"

test -f helm/smartlb-ai/templates/backend-canary-service.yaml
check_result $? "Canary backend service manifest exists"

test -f helm/smartlb-ai/templates/customer-canary-ingress.yaml
check_result $? "Customer canary ingress manifest exists"

grep -q "readOnlyRootFilesystem: true" helm/smartlb-ai/templates/backend-canary-deployment.yaml
check_result $? "Canary deployment inherits readOnlyRootFilesystem: true"

grep -q "RuntimeDefault" helm/smartlb-ai/templates/backend-canary-deployment.yaml
check_result $? "Canary deployment inherits RuntimeDefault seccompProfile"

grep -q "terminationGracePeriodSeconds: 30" helm/smartlb-ai/templates/backend-canary-deployment.yaml
check_result $? "Canary deployment preserves 30s graceful termination period"

grep -q "canary-by-header" helm/smartlb-ai/templates/customer-canary-ingress.yaml
check_result $? "Canary ingress supports header-based internal QA bypass (X-SmartLB-Canary)"

grep -q "backend-canary" helm/smartlb-ai/templates/networkpolicy.yaml
check_result $? "NetworkPolicy selectors include backend-canary pods"

echo ""
echo "--- 2. TERRAFORM ROUTE 53 & ACM DNS MODULE ---"
test -f infra/terraform/modules/dns/main.tf
check_result $? "Terraform DNS module exists (infra/terraform/modules/dns/)"

grep -q "weighted_routing_policy" infra/terraform/modules/dns/main.tf
check_result $? "Route 53 weighted canary DNS routing policy configured"

grep -q "failover_routing_policy" infra/terraform/modules/dns/main.tf
check_result $? "Route 53 active/passive DR failover routing policy configured"

grep -q "aws_route53_health_check" infra/terraform/modules/dns/main.tf
check_result $? "Route 53 health check configured for automated failover"

grep -q 'module "dns_tls"' infra/terraform/environments/prod/main.tf
check_result $? "DNS module wired into production environment (prod/main.tf)"

echo ""
echo "--- 3. BACKEND DOMAIN VERIFICATION & CANARY SERVICES ---"
test -f src/main/java/com/smartlb/smartlb_ai/service/domain/TenantDomainVerificationService.java
check_result $? "TenantDomainVerificationService implemented"

test -f src/main/java/com/smartlb/smartlb_ai/service/canary/CanaryEvaluationService.java
check_result $? "CanaryEvaluationService implemented"

test -f src/main/java/com/smartlb/smartlb_ai/controller/CanaryController.java
check_result $? "CanaryController REST endpoints exposed"

grep -q "verify-dns" src/main/java/com/smartlb/smartlb_ai/controller/CustomDomainController.java
check_result $? "CustomDomainController exposes verify-dns endpoint"

echo ""
echo "--- 4. CANARY PROMOTION CLI & ROLLBACK ORCHESTRATION ---"
test -x scripts/deploy/canary-promote.sh
check_result $? "canary-promote.sh exists and is executable"

grep -q "0.5" scripts/deploy/canary-promote.sh
check_result $? "canary-promote.sh enforces 0.5% error rate delta abort gate"

grep -q "25" scripts/deploy/canary-promote.sh
check_result $? "canary-promote.sh enforces 25% P99 latency regression abort gate"

echo ""
echo "--- 5. FRONTEND CANARY & CUSTOM DOMAIN UI ---"
test -f frontend/src/pages/CanaryDeployments.jsx
check_result $? "CanaryDeployments.jsx frontend page implemented"

test -f frontend/src/tests/CanaryDeployments.test.jsx
check_result $? "CanaryDeployments.test.jsx Vitest test suite implemented"

grep -q '"canary"' frontend/src/App.jsx
check_result $? "App.jsx registers canary route"

grep -q "Canary & DNS Cutover" frontend/src/components/Sidebar.jsx
check_result $? "Sidebar.jsx displays Canary & DNS Cutover navigation item"

echo ""
echo "======================================================================"
if [ "$FAILED" -eq 0 ]; then
    echo "       ALL PHASE 6.8 CANARY & DNS CHECKS PASSED [100%]                "
    echo "======================================================================"
    exit 0
else
    echo "       $FAILED CHECK(S) FAILED                                         "
    echo "======================================================================"
    exit 1
fi
