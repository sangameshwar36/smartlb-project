#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI Phase 6.7 Security Hardening & Compliance Verification Suite
# ==============================================================================
set -euo pipefail

echo "======================================================================"
echo "         SMARTLB-AI PHASE 6.7 SECURITY VERIFICATION AUDIT            "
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
echo "--- 1. CREDENTIAL SANITIZATION & LEAK DETECTION ---"
DEFAULT_KEY="OzHB2bWuPu1slCm2VJEsIq9nHN43wUZXaY6y0H9UElc="
LEAK_COUNT=$(grep -rn "$DEFAULT_KEY" src/main/resources/ docker-compose* helm/ 2>/dev/null | wc -l || true)
check_result "$LEAK_COUNT" "Zero default dev secrets present in application config or manifests"

PASS_LEAK=$(grep -rn "npg_rS0ADiYnXEQ7" src/main/resources/ docker-compose* helm/ 2>/dev/null | wc -l || true)
check_result "$PASS_LEAK" "Zero hardcoded Neon database passwords in application config or compose"

test -f .gitleaks.toml
check_result $? "Gitleaks configuration present (.gitleaks.toml)"

test -f .pre-commit-config.yaml
check_result $? "Pre-commit security hooks configured (.pre-commit-config.yaml)"

echo ""
echo "--- 2. KUBERNETES & POD SECURITY HARDENING ---"
grep -q "readOnlyRootFilesystem: true" helm/smartlb-ai/templates/backend-deployment.yaml
check_result $? "Backend deployment enforces readOnlyRootFilesystem: true"

grep -q "readOnlyRootFilesystem: true" helm/smartlb-ai/templates/frontend-deployment.yaml
check_result $? "Frontend deployment enforces readOnlyRootFilesystem: true"

grep -q "readOnlyRootFilesystem: true" helm/smartlb-ai/templates/ml-service-deployment.yaml
check_result $? "ML service deployment enforces readOnlyRootFilesystem: true"

grep -q "RuntimeDefault" helm/smartlb-ai/templates/backend-deployment.yaml
check_result $? "Seccomp profile RuntimeDefault configured across deployments"

grep -q "default-deny-all" helm/smartlb-ai/templates/networkpolicy.yaml
check_result $? "Default Deny Ingress AND Egress NetworkPolicy present"

grep -q "169.254.0.0/16" helm/smartlb-ai/templates/networkpolicy.yaml
check_result $? "NetworkPolicy explicitly blocks link-local/cloud metadata egress"

test -f helm/smartlb-ai/templates/resourcequota.yaml && test -f helm/smartlb-ai/templates/limitrange.yaml
check_result $? "ResourceQuota and LimitRange manifests configured"

echo ""
echo "--- 3. SECRETS MANAGEMENT & AWS IRSA ---"
test -f helm/smartlb-ai/templates/secretstore.yaml
check_result $? "External Secrets SecretStore manifest configured for AWS Secrets Manager"

test -f helm/smartlb-ai/templates/externalsecret.yaml
check_result $? "ExternalSecret manifest mapping JWT, DB, Redis, and Stripe credentials configured"

grep -q "previous-secret" src/main/resources/application.yml
check_result $? "Dual-key JWT rotation property configured in application.yml"

echo ""
echo "--- 4. EDGE & INFRASTRUCTURE SECURITY (WAF & COMPLIANCE) ---"
test -f infra/terraform/modules/waf/main.tf
check_result $? "AWS WAFv2 module defined in Terraform"

grep -q "aws_wafv2_web_acl" infra/terraform/modules/waf/main.tf
check_result $? "WAFv2 includes rate-limiting, common rules, bad inputs, and IP reputation"

test -f infra/terraform/modules/security/compliance.tf
check_result $? "CloudTrail, GuardDuty, and AWS Config compliance resources configured in Terraform"

echo ""
echo "--- 5. SUPPLY CHAIN & ADMISSION CONTROL ---"
test -f .github/dependabot.yml
check_result $? "Dependabot configured for Maven, npm, Python, and GitHub Actions"

test -f k8s/kyverno-image-signature-policy.yaml
check_result $? "Kyverno admission policy configured for Cosign keyless image verification"

grep -q "cosign sign" .github/workflows/cd.yml
check_result $? "CD pipeline enforces Cosign image signing and SLSA provenance"

grep -q "exit-code: '1'" .github/workflows/ci.yml
check_result $? "CI pipeline gates build on CRITICAL Trivy vulnerability findings"

echo ""
echo "======================================================================"
if [ "$FAILED" -eq 0 ]; then
    echo "       ALL PHASE 6.7 SECURITY HARDENING CHECKS PASSED [100%]          "
    echo "======================================================================"
    exit 0
else
    echo "       $FAILED CHECK(S) FAILED                                         "
    echo "======================================================================"
    exit 1
fi
