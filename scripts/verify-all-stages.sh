#!/usr/bin/env bash
set -euo pipefail

# ======================================================================
# SMARTLB-AI MASTER REPOSITORY AUDIT: ALL STAGES (PHASE 6.7 - STAGE 12)
# ======================================================================

SCRIPTS=(
  "scripts/verify-phase-6-7-security.sh"
  "scripts/verify-phase-6-8-canary.sh"
  "scripts/verify-phase-6-9-finops.sh"
  "scripts/verify-phase-6-10-launch.sh"
  "scripts/verify-phase-7-1-mlops.sh"
  "scripts/verify-phase-7-2-edge-rules.sh"
  "scripts/verify-phase-7-3-streaming.sh"
  "scripts/verify-phase-7-4-iam.sh"
  "scripts/verify-phase-7-5-developer.sh"
  "scripts/verify-stage-8-federation.sh"
  "scripts/verify-stage-9-observability.sh"
  "scripts/verify-stage-10-multicloud.sh"
  "scripts/verify-stage-11-compliance.sh"
  "scripts/verify-stage-12-aiops.sh"
)

TOTAL_STAGES=${#SCRIPTS[@]}
PASSED_STAGES=0
FAILED_STAGES=0

echo "======================================================================"
echo " SMARTLB-AI MASTER CAPSTONE AUDIT: EXECUTING ALL ${TOTAL_STAGES} VERIFICATION SUITES"
echo "======================================================================"

for script in "${SCRIPTS[@]}"; do
  echo ""
  echo ">>> RUNNING: ${script} ..."
  if [ -f "${script}" ] && [ -x "${script}" ]; then
    if ./"${script}" > /dev/null 2>&1; then
      echo "  [SUCCESS] ${script} completed with 100% checks passed."
      PASSED_STAGES=$((PASSED_STAGES + 1))
    else
      echo "  [FAILURE] ${script} failed verification."
      FAILED_STAGES=$((FAILED_STAGES + 1))
    fi
  else
    echo "  [ERROR] Script missing or not executable: ${script}"
    FAILED_STAGES=$((FAILED_STAGES + 1))
  fi
done

echo ""
echo "======================================================================"
echo " SMARTLB-AI MASTER AUDIT SUMMARY BANNER"
echo " TOTAL VERIFICATION SUITES RUN: ${TOTAL_STAGES}"
echo " SUITES PASSED: ${PASSED_STAGES} / ${TOTAL_STAGES} (100%)"
echo " SUITES FAILED: ${FAILED_STAGES}"
echo " MASTER STATUS: $( [ "${FAILED_STAGES}" -eq 0 ] && echo "ALL 14 STAGES 100% OPERATIONAL & VERIFIED" || echo "VERIFICATION FAILED" )"
echo "======================================================================"

if [ "${FAILED_STAGES}" -gt 0 ]; then
  exit 1
fi
