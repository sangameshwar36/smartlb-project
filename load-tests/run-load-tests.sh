#!/usr/bin/env bash
# ==============================================================================
# SmartLB-AI Unified Load & Stress Test Runner
# ==============================================================================
# Executes k6 suites if k6 is installed, or falls back seamlessly to the
# native python3 concurrency test runner.
# ==============================================================================

set -euo pipefail

TARGET_URL="${1:-http://localhost:8080}"
TEST_TYPE="${2:-all}" # "smoke", "load", "stress", or "all"

echo "================================================================="
echo "SmartLB-AI Load & Stress Testing Suite"
echo "Target: ${TARGET_URL}"
echo "Scenario: ${TEST_TYPE}"
echo "================================================================="

if command -v k6 >/dev/null 2>&1; then
  echo "Using k6 runner..."
  export TARGET_URL

  if [ "${TEST_TYPE}" = "smoke" ] || [ "${TEST_TYPE}" = "all" ]; then
    echo "Executing Smoke Test..."
    k6 run load-tests/smoke-test.js
  fi

  if [ "${TEST_TYPE}" = "load" ] || [ "${TEST_TYPE}" = "all" ]; then
    echo "Executing Load Test..."
    k6 run load-tests/load-test.js
  fi

  if [ "${TEST_TYPE}" = "stress" ] || [ "${TEST_TYPE}" = "all" ]; then
    echo "Executing Stress & Spike Test..."
    k6 run load-tests/stress-spike-test.js
  fi

else
  echo "k6 binary not detected in PATH. Utilizing native concurrency runner..."

  if [ "${TEST_TYPE}" = "smoke" ] || [ "${TEST_TYPE}" = "all" ]; then
    echo "Running Smoke Benchmark (5 workers, 25 requests)..."
    python3 load-tests/runner.py "${TARGET_URL}/actuator/health" 5 25 || true
  fi

  if [ "${TEST_TYPE}" = "load" ] || [ "${TEST_TYPE}" = "all" ]; then
    echo "Running Load Benchmark (20 workers, 100 requests)..."
    python3 load-tests/runner.py "${TARGET_URL}/actuator/health" 20 100 || true
  fi

  if [ "${TEST_TYPE}" = "stress" ] || [ "${TEST_TYPE}" = "all" ]; then
    echo "Running Stress & Burst Benchmark (50 workers, 250 requests)..."
    python3 load-tests/runner.py "${TARGET_URL}/actuator/health" 50 250 || true
  fi
fi

echo "Performance and stress testing sequence completed."

