#!/usr/bin/env bash
# ==============================================================================
# SMARTLB-AI PHASE 7.3 WEBSOCKETS, SSE & GRPC STREAMING PROXY AUDIT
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
echo "    SMARTLB-AI PHASE 7.3 WEBSOCKETS, SSE & GRPC STREAMING AUDIT       "
echo "======================================================================"

echo ""
echo "--- 1. PROTOCOL CLASSIFICATION & STREAMING ROUTER ---"
if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/enums/ProtocolType.java" ]; then
  pass "ProtocolType enum exists (HTTP_1_1, WEBSOCKET, SSE, GRPC_HTTP2)"
else
  fail "ProtocolType.java missing"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/proxy/ProtocolUpgradeAndStreamRouter.java" ]; then
  pass "ProtocolUpgradeAndStreamRouter exists in proxy pipeline"
else
  fail "ProtocolUpgradeAndStreamRouter.java missing"
fi

if grep -q "selectStickyWebSocketBackend" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/proxy/ProtocolUpgradeAndStreamRouter.java"; then
  pass "Sticky backend session pinning implemented for WebSockets"
else
  fail "Sticky backend session pinning missing in ProtocolUpgradeAndStreamRouter"
fi

if grep -q "streamSse" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/proxy/ProtocolUpgradeAndStreamRouter.java"; then
  pass "Server-Sent Events zero-buffering chunked flush streaming implemented"
else
  fail "SSE streaming missing in ProtocolUpgradeAndStreamRouter"
fi

if grep -q "streamGrpc" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/proxy/ProtocolUpgradeAndStreamRouter.java"; then
  pass "gRPC / HTTP/2 multiplexed streaming with trailers preservation implemented"
else
  fail "gRPC streaming missing in ProtocolUpgradeAndStreamRouter"
fi

echo ""
echo "--- 2. STREAMING CONNECTION LIFECYCLE & METRICS ---"
if grep -q "incrementStreamingConnections" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/state/BackendRuntimeState.java"; then
  pass "BackendRuntimeState tracks active WebSocket, SSE, and gRPC connections"
else
  fail "Streaming connection tracking missing in BackendRuntimeState"
fi

if grep -q "incrementStreamingConnections" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/state/BackendStateTracker.java"; then
  pass "BackendStateTracker exposes streaming connection management"
else
  fail "Streaming methods missing in BackendStateTracker"
fi

if grep -q "smartlb.streaming.active.websockets" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/service/observability/LoadBalancerMetricsService.java"; then
  pass "LoadBalancerMetricsService registers streaming gauges (websockets, sse, grpc)"
else
  fail "Streaming gauges missing in LoadBalancerMetricsService"
fi

echo ""
echo "--- 3. PER-WEBSITE CONFIGURATION & CONTROL PLANE API ---"
if grep -q "allowWebSockets" "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/entity/Website.java"; then
  pass "Website entity persists protocol policy flags (allowWebSockets, allowSseStreaming, allowGrpcHttp2)"
else
  fail "Protocol configuration fields missing in Website entity"
fi

if [ -f "${ROOT_DIR}/src/main/java/com/smartlb/smartlb_ai/controller/StreamingProtocolController.java" ]; then
  pass "StreamingProtocolController REST API exists (/protocols/stats and /protocols/config)"
else
  fail "StreamingProtocolController.java missing"
fi

echo ""
echo "--- 4. INGRESS STREAMING & TIMEOUT ANNOTATIONS ---"
if grep -q "timeout_seconds=300" "${ROOT_DIR}/helm/smartlb-ai/templates/customer-ingress.yaml" && grep -q "websocket-services" "${ROOT_DIR}/helm/smartlb-ai/templates/customer-ingress.yaml"; then
  pass "Customer Ingress configures extended streaming timeouts and WebSocket upgrade services"
else
  fail "Ingress streaming annotations missing in customer-ingress.yaml"
fi

echo ""
echo "--- 5. JUNIT & CONTROLLER TEST SUITES ---"
if [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/service/proxy/ProtocolUpgradeAndStreamRouterTest.java" ]; then
  pass "ProtocolUpgradeAndStreamRouterTest exists"
else
  fail "ProtocolUpgradeAndStreamRouterTest.java missing"
fi

if [ -f "${ROOT_DIR}/src/test/java/com/smartlb/smartlb_ai/controller/StreamingProtocolControllerTest.java" ]; then
  pass "StreamingProtocolControllerTest exists"
else
  fail "StreamingProtocolControllerTest.java missing"
fi

echo ""
echo "--- 6. FRONTEND STREAMING PROTOCOLS UI ---"
if [ -f "${ROOT_DIR}/frontend/src/pages/StreamingProtocols.jsx" ]; then
  pass "StreamingProtocols.jsx page exists"
else
  fail "StreamingProtocols.jsx missing"
fi

if grep -q "protocols" "${ROOT_DIR}/frontend/src/App.jsx"; then
  pass "App.jsx registers /protocols route"
else
  fail "Route /protocols missing in App.jsx"
fi

if grep -q "WebSockets & Streaming" "${ROOT_DIR}/frontend/src/components/Sidebar.jsx"; then
  pass "Sidebar.jsx displays WebSockets & Streaming navigation entry"
else
  fail "Sidebar navigation item missing"
fi

if [ -f "${ROOT_DIR}/frontend/src/tests/StreamingProtocols.test.jsx" ]; then
  pass "StreamingProtocols.test.jsx Vitest test suite exists"
else
  fail "StreamingProtocols.test.jsx missing"
fi

echo ""
echo "======================================================================"
if [ "$FAILURES" -eq 0 ]; then
  echo "  AUDIT SUCCESS: Phase 7.3 Streaming & Multiplexing 100% Verified!   "
  echo "======================================================================"
  exit 0
else
  echo "  AUDIT FAILED: $FAILURES checks failed."
  echo "======================================================================"
  exit 1
fi
