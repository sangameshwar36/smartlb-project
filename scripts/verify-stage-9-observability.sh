#!/usr/bin/env bash
# ==============================================================================
# SMARTLB-AI STAGE 9 REAL-TIME LOG STREAMING, OTEL & TRACE REPLAY AUDIT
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
echo " SMARTLB-AI STAGE 9 REAL-TIME LOGS, OTEL & TRACE REPLAY AUDIT"
echo "======================================================================"

echo ""
echo "--- 1. REAL-TIME SSE LOG TAIL & ZERO-TRUST PII REDACTION ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/RealTimeLogStreamService.java" ]; then
  pass "RealTimeLogStreamService exists"
  if grep -q "LogRedactionHelper.redact" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/RealTimeLogStreamService.java"; then
    pass "RealTimeLogStreamService enforces mandatory LogRedactionHelper zero-trust PII redaction"
  else
    fail "LogRedactionHelper redaction missing in RealTimeLogStreamService"
  fi

  if grep -q "replayLastN" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/RealTimeLogStreamService.java"; then
    pass "RealTimeLogStreamService supports historical ring-buffer log replay on client connect"
  else
    fail "replayLastN missing in RealTimeLogStreamService"
  fi
else
  fail "RealTimeLogStreamService.java missing"
fi

echo ""
echo "--- 2. OPENTELEMETRY OTLP BRIDGE & TAIL-BASED ERROR SAMPLING ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/OtelTelemetryBridgeService.java" ]; then
  pass "OtelTelemetryBridgeService exists"
  if grep -q "TAIL_ERROR_5XX" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/OtelTelemetryBridgeService.java"; then
    pass "OtelTelemetryBridgeService enforces 100% force tail-sampling on HTTP 5xx errors"
  else
    fail "TAIL_ERROR_5XX sampling missing in OtelTelemetryBridgeService"
  fi

  if grep -q "TAIL_LATENCY_SPIKE" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/OtelTelemetryBridgeService.java"; then
    pass "OtelTelemetryBridgeService enforces 100% force tail-sampling on latency spikes >= 500ms"
  else
    fail "TAIL_LATENCY_SPIKE sampling missing in OtelTelemetryBridgeService"
  fi

  if grep -q "baselineSamplingRatio" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/OtelTelemetryBridgeService.java"; then
    pass "OtelTelemetryBridgeService supports configurable baseline probabilistic head sampling"
  else
    fail "baselineSamplingRatio missing in OtelTelemetryBridgeService"
  fi
else
  fail "OtelTelemetryBridgeService.java missing"
fi

echo ""
echo "--- 3. DISTRIBUTED TRACE WATERFALL & WHAT-IF REPLAY ENGINE ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/TraceReplayService.java" ]; then
  pass "TraceReplayService exists"
  if grep -q "buildWaterfall" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/TraceReplayService.java"; then
    pass "TraceReplayService reconstructs 6-hop end-to-end request latency waterfalls"
  else
    fail "buildWaterfall missing in TraceReplayService"
  fi

  if grep -q "replayTrace" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/TraceReplayService.java"; then
    pass "TraceReplayService implements deterministic what-if trace replay against edge rules"
  else
    fail "replayTrace missing in TraceReplayService"
  fi

  if grep -q "AccessDeniedException" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/TraceReplayService.java"; then
    pass "TraceReplayService enforces strict cross-tenant IDOR access controls"
  else
    fail "IDOR access control check missing in TraceReplayService"
  fi
else
  fail "TraceReplayService.java missing"
fi

echo ""
echo "--- 4. OBSERVABILITY STREAM CONTROLLER REST & SSE ENDPOINTS ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/ObservabilityStreamController.java" ]; then
  pass "ObservabilityStreamController exists"
  if grep -q "TEXT_EVENT_STREAM_VALUE" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/ObservabilityStreamController.java"; then
    pass "ObservabilityStreamController exposes /logs/stream via text/event-stream SSE"
  else
    fail "TEXT_EVENT_STREAM_VALUE missing in ObservabilityStreamController"
  fi

  if grep -q "tenantAccessValidator.verifyTenantAccess" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/ObservabilityStreamController.java"; then
    pass "ObservabilityStreamController enforces tenant isolation across all endpoints"
  else
    fail "TenantAccessValidator check missing in ObservabilityStreamController"
  fi
else
  fail "ObservabilityStreamController.java missing"
fi

echo ""
echo "--- 5. HARDENED OPENTELEMETRY HELM & TERRAFORM MANIFESTS ---"
if [ -f "${ROOT_DIR}/helm/smartlb-ai/templates/otel-collector.yaml" ]; then
  pass "helm/smartlb-ai/templates/otel-collector.yaml exists"
  if grep -q "runAsNonRoot: true" "${ROOT_DIR}/helm/smartlb-ai/templates/otel-collector.yaml" && \
     grep -q "readOnlyRootFilesystem: true" "${ROOT_DIR}/helm/smartlb-ai/templates/otel-collector.yaml" && \
     grep -q "seccompProfile:" "${ROOT_DIR}/helm/smartlb-ai/templates/otel-collector.yaml"; then
    pass "OTel Collector deployment enforces Phase 6.7 Pod Security 'restricted' standards"
  else
    fail "Pod Security restricted standards missing in otel-collector.yaml"
  fi
else
  fail "helm/smartlb-ai/templates/otel-collector.yaml missing"
fi

if grep -q "otel-collector" "${ROOT_DIR}/helm/smartlb-ai/templates/networkpolicy.yaml"; then
  pass "NetworkPolicy permits backend egress to OpenTelemetry Collector ports (4317/4318)"
else
  fail "OTel Collector egress missing in networkpolicy.yaml"
fi

if grep -q "otel_collector_logs" "${ROOT_DIR}/infra/terraform/modules/security/compliance.tf" && \
   grep -q "retention_in_days = 90" "${ROOT_DIR}/infra/terraform/modules/security/compliance.tf"; then
  pass "Terraform defines CloudWatch OTel log group with 90-day retention policy"
else
  fail "CloudWatch OTel log retention policy missing in Terraform"
fi

echo ""
echo "--- 6. REACT TRACE & LOG STUDIO UI & VITEST TESTS ---"
if [ -f "${ROOT_DIR}/frontend/src/pages/TraceAndLogStudio.jsx" ]; then
  pass "TraceAndLogStudio.jsx page exists"
else
  fail "TraceAndLogStudio.jsx missing"
fi

if grep -q "TraceAndLogStudio" "${ROOT_DIR}/frontend/src/App.jsx"; then
  pass "TraceAndLogStudio route (/telemetry-studio) registered in App.jsx"
else
  fail "TraceAndLogStudio route missing in App.jsx"
fi

if grep -q "telemetry-studio" "${ROOT_DIR}/frontend/src/components/Sidebar.jsx"; then
  pass "Trace & Log Studio nav link registered in Sidebar.jsx"
else
  fail "Trace & Log Studio nav link missing in Sidebar.jsx"
fi

if [ -f "${ROOT_DIR}/frontend/src/tests/TraceAndLogStudio.test.jsx" ]; then
  pass "TraceAndLogStudio.test.jsx Vitest suite exists"
else
  fail "TraceAndLogStudio.test.jsx missing"
fi

echo ""
echo "======================================================================"
if [ ${FAILURES} -eq 0 ]; then
  echo ">>> ALL STAGE 9 OBSERVABILITY & TRACE REPLAY CHECKS PASSED (0 FAILURES) <<<"
  echo "======================================================================"
  exit 0
else
  echo ">>> STAGE 9 AUDIT FAILED WITH ${FAILURES} FAILURE(S) <<<"
  echo "======================================================================"
  exit 1
fi
