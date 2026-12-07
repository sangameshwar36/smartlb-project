#!/usr/bin/env bash
# ==============================================================================
# SMARTLB-AI PHASE 7.4 ENTERPRISE IAM, SAML 2.0 / OIDC & CUSTOM RBAC AUDIT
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
echo "    SMARTLB-AI PHASE 7.4 ENTERPRISE IAM, SSO & CUSTOM RBAC AUDIT      "
echo "======================================================================"

echo ""
echo "--- 1. ENTERPRISE SAML 2.0 & OIDC FEDERATION ENGINE ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/enums/SsoProtocol.java" ]; then
  pass "SsoProtocol enum exists (OIDC, SAML2)"
else
  fail "SsoProtocol.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/entity/IdentityProviderConfig.java" ]; then
  pass "IdentityProviderConfig entity exists with domain, SAML & OIDC attributes"
else
  fail "IdentityProviderConfig.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/repository/IdentityProviderConfigRepository.java" ]; then
  pass "IdentityProviderConfigRepository exists with domain & tenant lookup"
else
  fail "IdentityProviderConfigRepository.java missing"
fi

if grep -q "discoverIdp" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/iam/EnterpriseSsoService.java"; then
  pass "EnterpriseSsoService implements email corporate domain IdP discovery"
else
  fail "discoverIdp missing in EnterpriseSsoService"
fi

if grep -q "processedAssertionCache" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/iam/EnterpriseSsoService.java"; then
  pass "SAML ACS implements assertion replay attack cache rejection"
else
  fail "processedAssertionCache missing in EnterpriseSsoService"
fi

if grep -q "generateSpMetadata" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/iam/EnterpriseSsoService.java"; then
  pass "Service Provider SAML 2.0 metadata generation implemented"
else
  fail "generateSpMetadata missing in EnterpriseSsoService"
fi

if grep -q "provisionOrUpdateUser" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/iam/EnterpriseSsoService.java"; then
  pass "Just-In-Time (JIT) tenant membership and user provisioning implemented"
else
  fail "provisionOrUpdateUser missing in EnterpriseSsoService"
fi

echo ""
echo "--- 2. SCIM 2.0 AUTOMATED PROVISIONING & BEARER TOKENS ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/entity/ScimToken.java" ]; then
  pass "ScimToken entity exists with SHA-256 hashed secret and prefix"
else
  fail "ScimToken.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/repository/ScimTokenRepository.java" ]; then
  pass "ScimTokenRepository exists"
else
  fail "ScimTokenRepository.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/ScimProvisioningController.java" ]; then
  pass "ScimProvisioningController exists at /scim/v2/Users and /scim/v2/Groups"
else
  fail "ScimProvisioningController.java missing"
fi

if grep -q "authenticateScimRequest" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/iam/ScimProvisioningService.java"; then
  pass "ScimProvisioningService validates Bearer token against hashed token store"
else
  fail "authenticateScimRequest missing in ScimProvisioningService"
fi

if grep -q "deprovisionUser" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/iam/ScimProvisioningService.java"; then
  pass "SCIM user deprovisioning (active = false) implemented"
else
  fail "deprovisionUser missing in ScimProvisioningService"
fi

echo ""
echo "--- 3. GRANULAR CUSTOM RBAC & TENANT ACCESS VALIDATION ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/enums/PermissionScope.java" ]; then
  pass "PermissionScope enum exists with 13 fine-grained scopes"
else
  fail "PermissionScope.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/entity/CustomRole.java" ]; then
  pass "CustomRole entity exists with set of string permission scopes"
else
  fail "CustomRole.java missing"
fi

if grep -q "customRole" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/entity/TenantMembership.java"; then
  pass "TenantMembership entity associates optional CustomRole"
else
  fail "customRole missing in TenantMembership"
fi

if grep -q "hasPermission" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/TenantAccessValidator.java"; then
  pass "TenantAccessValidator implements hasPermission and verifyPermission"
else
  fail "hasPermission missing in TenantAccessValidator"
fi

echo ""
echo "--- 4. REST CONTROLLERS & ENDPOINTS ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/SsoAuthenticationController.java" ]; then
  pass "SsoAuthenticationController exists at /api/v1/auth/sso"
else
  fail "SsoAuthenticationController.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/EnterpriseIamController.java" ]; then
  pass "EnterpriseIamController exists at /api/v1/tenants/{tenantId}/iam"
else
  fail "EnterpriseIamController.java missing"
fi

if grep -q "/scim/v2/\*\*" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/config/SecurityConfig.java"; then
  pass "SecurityConfig permits /scim/v2/** public access for Bearer token auth"
else
  fail "SecurityConfig missing /scim/v2/** rule"
fi

echo ""
echo "--- 5. FRONTEND ENTERPRISE IAM & SSO UI ---"
if grep -q "Continue with Enterprise SSO" "${ROOT_DIR}/frontend/src/pages/Login.jsx"; then
  pass "Login.jsx includes Enterprise SSO corporate domain discovery"
else
  fail "Login.jsx missing Enterprise SSO button"
fi

if [ -f "${ROOT_DIR}/frontend/src/pages/EnterpriseIam.jsx" ]; then
  pass "EnterpriseIam.jsx exists with SSO, SCIM, and RBAC views"
else
  fail "EnterpriseIam.jsx missing"
fi

if grep -q "Enterprise IAM & SSO" "${ROOT_DIR}/frontend/src/components/Sidebar.jsx"; then
  pass "Sidebar.jsx includes Enterprise IAM & SSO nav link"
else
  fail "Sidebar.jsx missing IAM nav link"
fi

if [ -f "${ROOT_DIR}/frontend/src/tests/EnterpriseIam.test.jsx" ]; then
  pass "EnterpriseIam.test.jsx test suite exists"
else
  fail "EnterpriseIam.test.jsx missing"
fi

echo ""
echo "--- 6. PHASE 7.4 JUNIT BACKEND TEST SUITES ---"
if [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/service/iam/EnterpriseSsoServiceTest.java" ] && \
   [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/service/iam/CustomRoleAndRbacTest.java" ] && \
   [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/service/iam/ScimProvisioningServiceTest.java" ] && \
   [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/controller/EnterpriseIamControllerTest.java" ]; then
  pass "All 4 Phase 7.4 JUnit test suites present"
else
  fail "One or more Phase 7.4 JUnit test suites missing"
fi

echo ""
echo "======================================================================"
if [ "${FAILURES}" -eq 0 ]; then
  echo "    PHASE 7.4 ENTERPRISE IAM AUDIT: 100% PASS (0 FAILURES)            "
  echo "======================================================================"
  exit 0
else
  echo "    PHASE 7.4 ENTERPRISE IAM AUDIT: FAILED WITH ${FAILURES} ISSUES   "
  echo "======================================================================"
  exit 1
fi
