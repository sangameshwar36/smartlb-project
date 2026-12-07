#!/usr/bin/env bash
# ==============================================================================
# SMARTLB-AI: STOP LOCAL FULL STACK
# ==============================================================================
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "${ROOT_DIR}"

echo "======================================================================"
echo " STOPPING SMARTLB-AI LOCAL STACK"
echo "======================================================================"

PID_FILE="${ROOT_DIR}/.local-pids"

if [ -f "${PID_FILE}" ]; then
  echo "Found PID file (${PID_FILE}). Terminating tracked processes..."
  while IFS= read -r pid || [ -n "$pid" ]; do
    if [ -n "$pid" ] && kill -0 "$pid" 2>/dev/null; then
      echo "  Killing tracked PID ${pid}..."
      kill -9 "$pid" 2>/dev/null || true
    fi
  done < "${PID_FILE}"
  rm -f "${PID_FILE}"
fi

# Clean up any remaining listeners on ports 8000, 8080, 5173, 9001, 9002
for port in 8000 8080 5173 9001 9002; do
  pids=$(lsof -ti :"${port}" 2>/dev/null || true)
  if [ -n "${pids}" ]; then
    echo "  Releasing port ${port} (killing PID(s): ${pids})..."
    for p in ${pids}; do
      kill -9 "$p" 2>/dev/null || true
    done
  fi
done

# Kill any stale python ML or mock server runners or smartlb java processes
pkill -9 -f "run_local_ml.py" 2>/dev/null || true
pkill -9 -f "mock_backends.py" 2>/dev/null || true
pkill -9 -f "smartlb_mock_servers.py" 2>/dev/null || true
pkill -9 -f "SmartlbAiApplication" 2>/dev/null || true
pkill -9 -f "vite --host 0.0.0.0 --port 5173" 2>/dev/null || true

# Clean up any stale H2 database lock files
rm -f "${ROOT_DIR}"/data/*.lock.db 2>/dev/null || true
rm -f "${ROOT_DIR}"/data/*.trace.db 2>/dev/null || true

sleep 1
echo "[SUCCESS] SmartLB-AI local stack processes and lock files stopped cleanly."
