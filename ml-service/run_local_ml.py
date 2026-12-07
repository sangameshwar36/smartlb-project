#!/usr/bin/env python3
"""
Lightweight Python ML Service Runner for Local Development & E2E Testing.
Attempts to launch standard FastAPI/Uvicorn if installed;
otherwise falls back seamlessly to standard library http.server on port 8000
so the entire SmartLB-AI stack boots with zero external dependencies.
"""

import sys
import json
import time
from http.server import HTTPServer, BaseHTTPRequestHandler

PORT = 8000

def try_launch_uvicorn():
    try:
        import uvicorn
        import fastapi
        print(f"[ML-SERVICE] Launching FastAPI via Uvicorn on port {PORT}...", flush=True)
        uvicorn.run("src.app:app", host="0.0.0.0", port=PORT, log_level="info")
        return True
    except ImportError:
        print("[ML-SERVICE] FastAPI/Uvicorn not installed globally. Starting zero-dependency fallback HTTP server...", flush=True)
        return False

class FallbackMLHandler(BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        # Quieter logging
        pass

    def do_GET(self):
        if self.path == "/health":
            self._send_json(200, {
                "status": "HEALTHY",
                "service": "smartlb-ml-service",
                "activeModel": "v1-arima-baseline",
                "shadowModel": "v2-rf-ensemble",
                "uptimeSeconds": 120
            })
        elif self.path == "/api/v1/models":
            self._send_json(200, {
                "activeModel": "v1-arima-baseline",
                "shadowModel": "v2-rf-ensemble",
                "models": [
                    {
                        "modelId": "v1-arima-baseline",
                        "algorithm": "ARIMA",
                        "status": "ACTIVE",
                        "mae": 1.42,
                        "mape": 4.12,
                        "promotedAt": "2026-11-24T12:00:00Z"
                    },
                    {
                        "modelId": "v2-rf-ensemble",
                        "algorithm": "RANDOM_FOREST",
                        "status": "SHADOW",
                        "mae": 1.15,
                        "mape": 3.48,
                        "promotedAt": None
                    }
                ]
            })
        elif self.path.startswith("/api/v1/models/drift"):
            self._send_json(200, {
                "driftDetected": False,
                "currentMae": 1.42,
                "baselineMae": 1.50,
                "psi": 0.042,
                "status": "HEALTHY",
                "recommendedAction": "MAINTAIN_ACTIVE_MODEL"
            })
        else:
            self._send_json(404, {"error": "Not Found", "path": self.path})

    def do_POST(self):
        content_length = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(content_length) if content_length > 0 else b"{}"
        try:
            req_data = json.loads(body.decode("utf-8")) if body else {}
        except Exception:
            req_data = {}

        if self.path in ("/predict/workload", "/predict/workload/shadow"):
            self._send_json(200, {
                "predictedRps": 1250.0,
                "confidenceLower": 1100.0,
                "confidenceUpper": 1400.0,
                "modelVersion": "v2-rf-ensemble" if "shadow" in self.path else "v1-arima-baseline",
                "algorithm": "ENSEMBLE_RF",
                "inferenceLatencyMs": 1.4
            })
        elif self.path == "/api/v1/models/retrain":
            self._send_json(200, {
                "status": "RETRAINING_STARTED",
                "trainingJobId": "train-job-local-001",
                "algorithm": req_data.get("algorithm", "RANDOM_FOREST"),
                "estimatedDurationSeconds": 5
            })
        elif self.path in ("/api/v1/models/promote", "/api/v1/models/rollback", "/api/v1/models/telemetry"):
            self._send_json(200, {
                "status": "SUCCESS",
                "action": self.path.split("/")[-1],
                "appliedAt": "2026-11-24T12:00:00Z"
            })
        elif self.path == "/predict/anomaly":
            self._send_json(200, {
                "isAnomaly": False,
                "anomalyScore": 0.05,
                "metric": "request_rate",
                "recommendation": "NONE"
            })
        else:
            self._send_json(200, {"status": "SUCCESS"})

    def _send_json(self, status, payload):
        resp_bytes = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(resp_bytes)))
        self.end_headers()
        self.wfile.write(resp_bytes)

def run_fallback():
    server = HTTPServer(("0.0.0.0", PORT), FallbackMLHandler)
    print(f"[ML-SERVICE] Python ML Service listening on http://localhost:{PORT} (zero-dependency fallback)", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[ML-SERVICE] Shutting down.", flush=True)

if __name__ == "__main__":
    if not try_launch_uvicorn():
        run_fallback()
