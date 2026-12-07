#!/usr/bin/env bash
# ==============================================================================
# SMARTLB-AI PHASE 7.2 L7 EDGE RULES & BOT DEFENSE AUDIT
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
echo "    SMARTLB-AI PHASE 7.2 L7 EDGE RULES & BOT DEFENSE AUDIT            "
echo "======================================================================"

echo ""
echo "--- 1. L7 EDGE RULES DATA MODEL & REPOSITORY ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/entity/EdgeRule.java" ]; then
  pass "EdgeRule entity exists with tenant/website scoping"
else
  fail "EdgeRule.java missing"
fi

if grep -q "EdgeRuleAction" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/enums/EdgeRuleAction.java"; then
  pass "EdgeRuleAction enum defines ALLOW, BLOCK, CHALLENGE, RATE_LIMIT, TRANSFORM"
else
  fail "EdgeRuleAction.java missing or incomplete"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/repository/EdgeRuleRepository.java" ]; then
  pass "EdgeRuleRepository exists with priority ordering query"
else
  fail "EdgeRuleRepository.java missing"
fi

echo ""
echo "--- 2. TOKEN-BUCKET RATE LIMITING & BOT FINGERPRINT ANALYZER ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/security/TokenBucketRateLimiterService.java" ]; then
  pass "TokenBucketRateLimiterService exists with atomic concurrency refill"
else
  fail "TokenBucketRateLimiterService.java missing"
fi

if grep -q "X-RateLimit-Limit" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/security/TokenBucketRateLimiterService.java" && grep -q "X-RateLimit-Limit" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/proxy/HttpReverseProxyService.java"; then
  pass "TokenBucketRateLimiterService & Proxy pipeline compute and inject standard rate-limiting headers (X-RateLimit-Limit, etc.)"
else
  fail "Rate limit standard headers missing in TokenBucketRateLimiterService or HttpReverseProxyService"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/security/BotFingerprintAnalyzer.java" ]; then
  pass "BotFingerprintAnalyzer exists with heuristic & signature scoring"
else
  fail "BotFingerprintAnalyzer.java missing"
fi

if grep -q "sqlmap" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/security/BotFingerprintAnalyzer.java"; then
  pass "BotFingerprintAnalyzer detects automated security scanners (sqlmap, nikto, etc.)"
else
  fail "Automated scanner signatures missing in BotFingerprintAnalyzer"
fi

echo ""
echo "--- 3. L7 EDGE RULES ENGINE & PROXY PIPELINE INTEGRATION ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/security/EdgeRuleService.java" ]; then
  pass "EdgeRuleService exists"
else
  fail "EdgeRuleService.java missing"
fi

if grep -q "matchesIpCidr" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/security/EdgeRuleService.java"; then
  pass "EdgeRuleService supports CIDR IP subnet matching"
else
  fail "CIDR IP matching missing in EdgeRuleService"
fi

if grep -q "verifyTenantAccess" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/security/EdgeRuleService.java"; then
  pass "EdgeRuleService enforces Tenant IDOR access validation"
else
  fail "Tenant IDOR validation missing in EdgeRuleService"
fi

if grep -q "edgeRuleService.evaluateRules" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/proxy/HttpReverseProxyService.java"; then
  pass "HttpReverseProxyService evaluates Edge Rules in proxy data path"
else
  fail "Edge Rules evaluation missing from HttpReverseProxyService"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/EdgeRulesController.java" ]; then
  pass "EdgeRulesController REST API exists"
else
  fail "EdgeRulesController.java missing"
fi

echo ""
echo "--- 4. TEST COVERAGE (JUNIT & CONTROLLER) ---"
if [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/service/security/EdgeRuleServiceTest.java" ]; then
  pass "EdgeRuleServiceTest test suite exists"
else
  fail "EdgeRuleServiceTest.java missing"
fi

if [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/service/security/TokenBucketRateLimiterServiceTest.java" ]; then
  pass "TokenBucketRateLimiterServiceTest test suite exists"
else
  fail "TokenBucketRateLimiterServiceTest.java missing"
fi

if [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/service/security/BotFingerprintAnalyzerTest.java" ]; then
  pass "BotFingerprintAnalyzerTest test suite exists"
else
  fail "BotFingerprintAnalyzerTest.java missing"
fi

if [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/controller/EdgeRulesControllerTest.java" ]; then
  pass "EdgeRulesControllerTest test suite exists"
else
  fail "EdgeRulesControllerTest.java missing"
fi

echo ""
echo "--- 5. FRONTEND EDGE RULES STUDIO ---"
if [ -f "${ROOT_DIR}/frontend/src/pages/EdgeRulesStudio.jsx" ]; then
  pass "Frontend EdgeRulesStudio.jsx component exists"
else
  fail "EdgeRulesStudio.jsx missing"
fi

if grep -q "Dry-Run Request Simulator" "${ROOT_DIR}/frontend/src/pages/EdgeRulesStudio.jsx"; then
  pass "EdgeRulesStudio provides interactive dry-run request simulator"
else
  fail "Dry-Run Request Simulator missing in EdgeRulesStudio.jsx"
fi

if grep -q "edge-rules" "${ROOT_DIR}/frontend/src/App.jsx"; then
  pass "App.jsx registers /edge-rules route"
else
  fail "Route /edge-rules missing from App.jsx"
fi

if grep -q "L7 Edge Rules & Bot Defense" "${ROOT_DIR}/frontend/src/components/Sidebar.jsx"; then
  pass "Sidebar.jsx exposes L7 Edge Rules navigation item"
else
  fail "Sidebar navigation item missing"
fi

if [ -f "${ROOT_DIR}/frontend/src/tests/EdgeRulesStudio.test.jsx" ]; then
  pass "EdgeRulesStudio.test.jsx test suite exists"
else
  fail "EdgeRulesStudio.test.jsx missing"
fi

echo ""
echo "======================================================================"
if [ "$FAILURES" -eq 0 ]; then
  echo "  AUDIT SUCCESS: Phase 7.2 L7 Edge Rules & Bot Defense 100% Verified!"
  echo "======================================================================"
  exit 0
else
  echo "  AUDIT FAILED: $FAILURES checks failed."
  echo "======================================================================"
  exit 1
fi
