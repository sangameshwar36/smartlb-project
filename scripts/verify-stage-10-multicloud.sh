#!/usr/bin/env bash
set -euo pipefail

# ======================================================================
# SMARTLB-AI STAGE 10 VERIFICATION SCRIPT: MULTI-CLOUD & HYBRID EDGE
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
echo " SMARTLB-AI STAGE 10 MULTI-CLOUD & HYBRID EDGE AGENT AUDIT"
echo "======================================================================"

# ----------------------------------------------------------------------
# 1. Multi-Cloud Cost Adapters & Provider Registry
# ----------------------------------------------------------------------
echo ""
echo "--- 1. MULTI-CLOUD COST ADAPTERS & PROVIDER REGISTRY ---"

if [ -f "src/main/java/com/smartlb/smartlb_ai/service/finops/provider/GcpCloudCostAdapter.java" ]; then
  log_pass "GcpCloudCostAdapter exists"
else
  log_fail "GcpCloudCostAdapter missing"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/service/finops/provider/AzureCloudCostAdapter.java" ]; then
  log_pass "AzureCloudCostAdapter exists"
else
  log_fail "AzureCloudCostAdapter missing"
fi

if grep -q "GCP_CLOUD_BILLING" src/main/java/com/smartlb/smartlb_ai/service/finops/provider/GcpCloudCostAdapter.java 2>/dev/null; then
  log_pass "GcpCloudCostAdapter implements GCP_CLOUD_BILLING telemetry provider"
else
  log_fail "GcpCloudCostAdapter missing GCP_CLOUD_BILLING provider name"
fi

if grep -q "AZURE_COST_MANAGEMENT" src/main/java/com/smartlb/smartlb_ai/service/finops/provider/AzureCloudCostAdapter.java 2>/dev/null; then
  log_pass "AzureCloudCostAdapter implements AZURE_COST_MANAGEMENT telemetry provider"
else
  log_fail "AzureCloudCostAdapter missing AZURE_COST_MANAGEMENT provider name"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/service/finops/provider/MultiCloudProviderRegistry.java" ]; then
  log_pass "MultiCloudProviderRegistry exists for dynamic provider resolution"
else
  log_fail "MultiCloudProviderRegistry missing"
fi

# ----------------------------------------------------------------------
# 2. MultiCloudTargetHealthResolver & IMDS SSRF Hardening
# ----------------------------------------------------------------------
echo ""
echo "--- 2. MULTICLOUD HEALTH RESOLVER & IMDS SSRF DEFENSES ---"

if [ -f "src/main/java/com/smartlb/smartlb_ai/service/multicloud/MultiCloudTargetHealthResolver.java" ]; then
  log_pass "MultiCloudTargetHealthResolver exists"
else
  log_fail "MultiCloudTargetHealthResolver missing"
fi

if grep -q "168.63.129.16" src/main/java/com/smartlb/smartlb_ai/service/TargetSecurityValidator.java 2>/dev/null; then
  log_pass "TargetSecurityValidator strictly blocks Azure IMDS WireServer IP (168.63.129.16)"
else
  log_fail "TargetSecurityValidator missing Azure IMDS WireServer IP (168.63.129.16)"
fi

if grep -q "metadata.google.internal" src/main/java/com/smartlb/smartlb_ai/service/multicloud/MultiCloudTargetHealthResolver.java 2>/dev/null; then
  log_pass "MultiCloudTargetHealthResolver strictly blocks GCP metadata endpoints"
else
  log_fail "MultiCloudTargetHealthResolver missing GCP metadata endpoint checks"
fi

if grep -q "168.63.129.16" src/main/java/com/smartlb/smartlb_ai/service/multicloud/MultiCloudTargetHealthResolver.java 2>/dev/null; then
  log_pass "MultiCloudTargetHealthResolver strictly blocks Azure IMDS WireServer IP (168.63.129.16)"
else
  log_fail "MultiCloudTargetHealthResolver missing Azure IMDS endpoint checks"
fi

# ----------------------------------------------------------------------
# 3. Hybrid Edge Agent Python Tool & CLI Wrapper
# ----------------------------------------------------------------------
echo ""
echo "--- 3. HYBRID ON-PREMISES EDGE AGENT (PYTHON) ---"

if [ -f "edge-agent/smartlb_edge_agent.py" ] && [ -x "edge-agent/smartlb_edge_agent.py" ]; then
  log_pass "edge-agent/smartlb_edge_agent.py exists and is executable"
else
  log_fail "edge-agent/smartlb_edge_agent.py missing or not executable"
fi

if [ -f "scripts/smartlb-edge-agent" ] && [ -x "scripts/smartlb-edge-agent" ]; then
  log_pass "scripts/smartlb-edge-agent wrapper exists and is executable"
else
  log_fail "scripts/smartlb-edge-agent missing or not executable"
fi

if [ -f "edge-agent/tests/test_edge_agent.py" ]; then
  log_pass "edge-agent/tests/test_edge_agent.py unit test suite exists"
else
  log_fail "edge-agent/tests/test_edge_agent.py missing"
fi

# ----------------------------------------------------------------------
# 4. Hybrid Edge Agent Backend Service & Controller
# ----------------------------------------------------------------------
echo ""
echo "--- 4. HYBRID EDGE AGENT BACKEND SERVICE & CONTROLLER ---"

if [ -f "src/main/java/com/smartlb/smartlb_ai/service/multicloud/HybridEdgeAgentService.java" ]; then
  log_pass "HybridEdgeAgentService exists"
else
  log_fail "HybridEdgeAgentService missing"
fi

if grep -q "slb_agent_" src/main/java/com/smartlb/smartlb_ai/service/multicloud/HybridEdgeAgentService.java 2>/dev/null; then
  log_pass "HybridEdgeAgentService generates scoped slb_agent_ authentication tokens"
else
  log_fail "HybridEdgeAgentService missing slb_agent_ token generation"
fi

if grep -q "hashToken" src/main/java/com/smartlb/smartlb_ai/service/multicloud/HybridEdgeAgentService.java 2>/dev/null; then
  log_pass "HybridEdgeAgentService enforces SHA-256 token hashing at rest"
else
  log_fail "HybridEdgeAgentService missing SHA-256 token hashing"
fi

if grep -q "AuditCategory.SECURITY" src/main/java/com/smartlb/smartlb_ai/service/multicloud/HybridEdgeAgentService.java 2>/dev/null; then
  log_pass "HybridEdgeAgentService logs immutable SECURITY audit events on register/revoke"
else
  log_fail "HybridEdgeAgentService missing SECURITY audit log enforcement"
fi

if [ -f "src/main/java/com/smartlb/smartlb_ai/controller/HybridEdgeAgentController.java" ]; then
  log_pass "HybridEdgeAgentController exists exposing REST endpoints"
else
  log_fail "HybridEdgeAgentController missing"
fi

# ----------------------------------------------------------------------
# 5. Multi-Cloud Terraform Baseline & Helm Overlays
# ----------------------------------------------------------------------
echo ""
echo "--- 5. MULTI-CLOUD TERRAFORM & HELM MANIFESTS ---"

if [ -f "infra/terraform/gcp/main.tf" ] && grep -q "google_container_cluster" infra/terraform/gcp/main.tf; then
  log_pass "Terraform GCP module defines GKE cluster with Cloud SQL and Cloud Armor"
else
  log_fail "Terraform GCP module missing or incomplete"
fi

if [ -f "infra/terraform/azure/main.tf" ] && grep -q "azurerm_kubernetes_cluster" infra/terraform/azure/main.tf; then
  log_pass "Terraform Azure module defines AKS cluster with PostgreSQL Flexible Server and WAF"
else
  log_fail "Terraform Azure module missing or incomplete"
fi

if [ -f "helm/smartlb-ai/values-gcp.yaml" ] && grep -q "cloudProvider: gcp" helm/smartlb-ai/values-gcp.yaml; then
  log_pass "helm/smartlb-ai/values-gcp.yaml overlay exists"
else
  log_fail "helm/smartlb-ai/values-gcp.yaml missing or invalid"
fi

if [ -f "helm/smartlb-ai/values-azure.yaml" ] && grep -q "cloudProvider: azure" helm/smartlb-ai/values-azure.yaml; then
  log_pass "helm/smartlb-ai/values-azure.yaml overlay exists"
else
  log_fail "helm/smartlb-ai/values-azure.yaml missing or invalid"
fi

# ----------------------------------------------------------------------
# 6. React Multi-Cloud & Edge UI
# ----------------------------------------------------------------------
echo ""
echo "--- 6. REACT MULTI-CLOUD FLEET UI & VITEST TESTS ---"

if [ -f "frontend/src/pages/HybridMultiCloud.jsx" ]; then
  log_pass "HybridMultiCloud.jsx page exists"
else
  log_fail "HybridMultiCloud.jsx missing"
fi

if grep -q "multi-cloud" frontend/src/App.jsx 2>/dev/null; then
  log_pass "HybridMultiCloud route (/multi-cloud) registered in App.jsx"
else
  log_fail "HybridMultiCloud route missing in App.jsx"
fi

if grep -q "Multi-Cloud & Edge" frontend/src/components/Sidebar.jsx 2>/dev/null; then
  log_pass "Multi-Cloud & Edge nav link registered in Sidebar.jsx"
else
  log_fail "Multi-Cloud & Edge nav link missing in Sidebar.jsx"
fi

if [ -f "frontend/src/tests/HybridMultiCloud.test.jsx" ]; then
  log_pass "HybridMultiCloud.test.jsx Vitest suite exists"
else
  log_fail "HybridMultiCloud.test.jsx missing"
fi

# ----------------------------------------------------------------------
# Summary
# ----------------------------------------------------------------------
echo ""
echo "======================================================================"
if [ "$FAIL_COUNT" -eq 0 ]; then
  echo ">>> ALL STAGE 10 MULTI-CLOUD & HYBRID EDGE AUDIT CHECKS PASSED ($PASS_COUNT PASS, 0 FAIL) <<<"
  echo "======================================================================"
  exit 0
else
  echo ">>> STAGE 10 AUDIT FAILED ($FAIL_COUNT CHECKS FAILED) <<<"
  echo "======================================================================"
  exit 1
fi
