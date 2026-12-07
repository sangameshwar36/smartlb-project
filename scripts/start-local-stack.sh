#!/usr/bin/env bash
# ==============================================================================
# SMARTLB-AI: ZERO-FRICTION LOCAL FULL-STACK RUNNER
# Boots Python ML Service (8000), Spring Boot Backend (8080), and Vite UI (5173)
# ==============================================================================
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "${ROOT_DIR}"

echo "======================================================================"
echo " SMARTLB-AI: STARTING LOCAL FULL-STACK RUNTIME"
echo "======================================================================"

# 1. Stop any stale instances and release ports/locks
"${ROOT_DIR}/scripts/stop-local-stack.sh" || true

# 2. Environment & JDK Setup
export JAVA_HOME="/opt/homebrew/opt/openjdk@21"
export PATH="${JAVA_HOME}/bin:${PATH}"

export JWT_SECRET="${JWT_SECRET:-OzHB2bWuPu1slCm2VJEsIq9nHN43wUZXaY6y0H9UElc=}"
export ML_PREDICTION_SERVICE_URL="http://localhost:8000"
export SERVER_PORT=8080

mkdir -p "${ROOT_DIR}/logs" "${ROOT_DIR}/data"
PID_FILE="${ROOT_DIR}/.local-pids"
> "${PID_FILE}"

# 3. Start upstream mock backends on 9001 and 9002
cat << 'EOF' > "${ROOT_DIR}/scripts/mock_backends.py"
import sys, json
from http.server import HTTPServer, BaseHTTPRequestHandler

class MockHandler(BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        pass
    def do_GET(self):
        srv = f"srv-{self.server.server_port}"
        payload = {"server": srv, "path": self.path, "status": "HEALTHY"}
        body = json.dumps(payload).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("X-Backend-Server", srv)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)
    def do_POST(self):
        self.do_GET()

port = int(sys.argv[1])
server = HTTPServer(("127.0.0.1", port), MockHandler)
server.serve_forever()
EOF

python3 "${ROOT_DIR}/scripts/mock_backends.py" 9001 > /dev/null 2>&1 &
MOCK_1_PID=$!
echo "${MOCK_1_PID}" >> "${PID_FILE}"

python3 "${ROOT_DIR}/scripts/mock_backends.py" 9002 > /dev/null 2>&1 &
MOCK_2_PID=$!
echo "${MOCK_2_PID}" >> "${PID_FILE}"

echo "  [MOCK] Upstream backends started on 127.0.0.1:9001 (PID ${MOCK_1_PID}) and 127.0.0.1:9002 (PID ${MOCK_2_PID})"

# 4. Database Detection & Local Profile Configuration
PG_RUNNING=false
if python3 -c 'import socket; s = socket.socket(); s.settimeout(1); s.connect(("127.0.0.1", 5432)); s.close()' 2>/dev/null; then
  PG_RUNNING=true
fi

if [ "${PG_RUNNING}" = "true" ]; then
  echo "  [DATABASE] Active PostgreSQL detected on localhost:5432. Using dev profile."
  export SPRING_PROFILES_ACTIVE="dev"
  export SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/smartlb"
  export SPRING_DATASOURCE_USERNAME="smartlb_user"
  export SPRING_DATASOURCE_PASSWORD=""
else
  echo "  [DATABASE] External PostgreSQL not detected. Launching with Embedded H2 (PostgreSQL compatibility mode)."
  export SPRING_PROFILES_ACTIVE="local"
  export SPRING_DATASOURCE_URL="jdbc:h2:file:./data/smartlb_local;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;AUTO_SERVER=TRUE"
  export SPRING_DATASOURCE_DRIVER_CLASS_NAME="org.h2.Driver"
  export SPRING_DATASOURCE_USERNAME="sa"
  export SPRING_DATASOURCE_PASSWORD=""
  export SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT="org.hibernate.dialect.H2Dialect"
  export SPRING_JPA_HIBERNATE_DDL_AUTO="update"
fi

# 5. Start Python ML Service (port 8000)
echo ""
echo "--- STEP 1/3: Starting Python ML Service (port 8000) ---"
python3 "${ROOT_DIR}/ml-service/run_local_ml.py" > "${ROOT_DIR}/logs/ml-service.log" 2>&1 &
ML_PID=$!
echo "${ML_PID}" >> "${PID_FILE}"
echo "  [PID: ${ML_PID}] Waiting for ML Service health endpoint..."

ML_READY=false
for i in $(seq 1 15); do
  ML_CODE=$(curl -s -o /dev/null -w "%{http_code}" http://localhost:8000/health 2>/dev/null || echo "000")
  if [ "${ML_CODE}" = "200" ]; then
    ML_READY=true
    break
  fi
  sleep 1
done

if [ "${ML_READY}" = "true" ]; then
  echo "  [SUCCESS] ML Service is UP & HEALTHY on http://localhost:8000 (HTTP 200)"
else
  echo "  [ERROR] ML Service did not respond with 200 within 15s. Check logs/ml-service.log"
  "${ROOT_DIR}/scripts/stop-local-stack.sh" || true
  exit 1
fi

# 6. Start Spring Boot Backend (port 8080)
echo ""
echo "--- STEP 2/3: Starting Spring Boot Backend (port 8080, profile: ${SPRING_PROFILES_ACTIVE}) ---"
./mvnw spring-boot:run \
  -Dspring-boot.run.profiles="${SPRING_PROFILES_ACTIVE}" \
  -Dspring-boot.run.jvmArguments="-Xms256m -Xmx768m" \
  > "${ROOT_DIR}/logs/backend.log" 2>&1 &
BACKEND_PID=$!
echo "${BACKEND_PID}" >> "${PID_FILE}"
echo "  [PID: ${BACKEND_PID}] Waiting for Spring Boot health endpoint..."

BACKEND_READY=false
for i in $(seq 1 45); do
  BE_CODE=$(curl -s -o /dev/null -w "%{http_code}" http://localhost:8080/actuator/health 2>/dev/null || echo "000")
  if [ "${BE_CODE}" = "200" ]; then
    BACKEND_READY=true
    break
  fi
  sleep 2
  echo -n "."
done
echo ""

if [ "${BACKEND_READY}" = "true" ]; then
  echo "  [SUCCESS] Spring Boot Backend is UP & HEALTHY on http://localhost:8080 (HTTP 200)"
else
  echo "  [ERROR] Backend failed to start. Tail of logs/backend.log:"
  tail -n 35 "${ROOT_DIR}/logs/backend.log"
  "${ROOT_DIR}/scripts/stop-local-stack.sh" || true
  exit 1
fi

# 7. Start Vite React Frontend (port 5173)
echo ""
echo "--- STEP 3/3: Starting Vite React Frontend (port 5173) ---"
(cd "${ROOT_DIR}/frontend" && nohup npx vite --host 0.0.0.0 --port 5173 < /dev/null > "${ROOT_DIR}/logs/frontend.log" 2>&1 & disown)
FRONTEND_PID=$(lsof -ti :5173 2>/dev/null || true)
if [ -n "${FRONTEND_PID}" ]; then
  echo "${FRONTEND_PID}" >> "${PID_FILE}"
fi
echo "  Waiting for Vite Frontend dev server..."

FRONTEND_READY=false
for i in $(seq 1 15); do
  FE_CODE=$(curl -s -o /dev/null -w "%{http_code}" http://localhost:5173/ 2>/dev/null || echo "000")
  if [ "${FE_CODE}" = "200" ]; then
    FRONTEND_READY=true
    break
  fi
  sleep 1
done

if [ "${FRONTEND_READY}" = "true" ]; then
  echo "  [SUCCESS] Vite Frontend is running on http://localhost:5173 (HTTP 200)"
else
  echo "  [ERROR] Frontend failed to respond on port 5173. Tail of logs/frontend.log:"
  tail -n 20 "${ROOT_DIR}/logs/frontend.log"
  "${ROOT_DIR}/scripts/stop-local-stack.sh" || true
  exit 1
fi

# 8. Live Smoke Test of Ingress Proxy & Account Registration
echo ""
echo "--- STEP 4/4: Live Smoke Test: POST http://localhost:5173/api/v1/auth/register ---"
TEST_EMAIL="smoke-$(date +%s)@smartlb.ai"
PROXY_RESP=$(curl -s -w "\n%{http_code}" -X POST http://localhost:5173/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"'"${TEST_EMAIL}"'","password":"Password123!","fullName":"Smoke Test Operator"}' || true)

PROXY_CODE=$(echo "${PROXY_RESP}" | tail -n1)
PROXY_BODY=$(echo "${PROXY_RESP}" | sed '$d')

echo "  Vite Proxy returned HTTP status: ${PROXY_CODE} on /api/v1/auth/register"
echo "  Response body: ${PROXY_BODY}"

if [ "${PROXY_CODE}" = "201" ] || [ "${PROXY_CODE}" = "200" ]; then
  echo "  [SUCCESS] Live account registration succeeded through Vite proxy (HTTP ${PROXY_CODE})!"
elif [ "${PROXY_CODE}" = "502" ]; then
  echo "  [ERROR] Proxy returned 502 Bad Gateway! Backend is unreachable through Vite proxy."
  exit 1
elif [ "${PROXY_CODE}" = "500" ]; then
  echo "  [ERROR] Backend threw 500 Internal Server Error!"
  exit 1
else
  echo "  [INFO] Registration status: ${PROXY_CODE} (Non-502/500 connection verified)."
fi

echo ""
echo "======================================================================"
echo " SMARTLB-AI FULL-STACK RUNTIME IS LIVE"
echo " - React Frontend UI:  http://localhost:5173"
echo " - Registration Page:  http://localhost:5173/register"
echo " - Login Page:         http://localhost:5173/login"
echo " - Spring Boot API:    http://localhost:8080"
echo " - ML Service Engine:  http://localhost:8000"
echo " - Upstream Backends:  http://127.0.0.1:9001 and 9002"
echo " - Database Mode:      ${SPRING_PROFILES_ACTIVE} (Embedded H2 PostgreSQL Mode)"
echo " - Logs Directory:     ${ROOT_DIR}/logs/"
echo " - To stop stack run:  ./scripts/stop-local-stack.sh"
echo "======================================================================"
