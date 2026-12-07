#!/usr/bin/env python3
"""
SmartLB-AI Hybrid On-Premises Edge Agent
Zero-dependency Python 3 agent that runs inside private VPCs / customer datacenters.
Establishes outbound-only HTTPS telemetry heartbeats and relays local backend server health.
"""

import argparse
import json
import logging
import os
import socket
import sys
import time
import urllib.request
import urllib.error

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s"
)
logger = logging.getLogger("smartlb-edge-agent")


def probe_local_backend(target: str, timeout_sec: float = 2.0) -> dict:
    """Probes a local backend host:port via TCP socket connect and measures round-trip latency."""
    try:
        parts = target.split(":")
        host = parts[0]
        port = int(parts[1]) if len(parts) > 1 else 80

        start_time = time.time()
        with socket.create_connection((host, port), timeout=timeout_sec):
            latency_ms = (time.time() - start_time) * 1000.0
            return {
                "host": host,
                "port": port,
                "healthy": True,
                "latencyMs": round(latency_ms, 2)
            }
    except Exception as e:
        logger.debug("Probe failed for target %s: %s", target, e)
        return {
            "host": target.split(":")[0],
            "port": int(target.split(":")[1]) if ":" in target else 80,
            "healthy": False,
            "latencyMs": 0.0
        }


def collect_telemetry(mock: bool = False, probe_targets: list = None) -> dict:
    """Collects system resources and probes local upstream backends."""
    if mock:
        return {
            "cpuUtilizationPct": 18.5,
            "memoryUtilizationPct": 42.0,
            "localBackends": [
                {"host": "10.0.1.10", "port": 8080, "healthy": True, "latencyMs": 1.2},
                {"host": "10.0.1.11", "port": 8080, "healthy": True, "latencyMs": 1.4},
                {"host": "10.0.1.12", "port": 8080, "healthy": True, "latencyMs": 1.8}
            ]
        }

    # Best-effort resource metrics
    cpu = 15.0
    mem = 40.0
    try:
        # Load averages on Linux / macOS
        load1, _, _ = os.getloadavg()
        cpu = min(100.0, round(load1 * 25.0, 1))
    except Exception:
        pass

    targets = probe_targets or ["127.0.0.1:8080"]
    backends = [probe_local_backend(t) for t in targets]

    return {
        "cpuUtilizationPct": cpu,
        "memoryUtilizationPct": mem,
        "localBackends": backends
    }


def send_heartbeat(endpoint: str, tenant_id: int, agent_id: str, token: str, site: str, payload: dict) -> dict:
    """Sends outbound-only HTTPS heartbeat to SmartLB-AI control plane."""
    url = f"{endpoint.rstrip('/')}/api/v1/tenants/{tenant_id}/edge-agents/heartbeat"
    req_body = {
        "agentIdentifier": agent_id,
        "siteLabel": site,
        "cpuUtilizationPct": payload.get("cpuUtilizationPct", 0.0),
        "memoryUtilizationPct": payload.get("memoryUtilizationPct", 0.0),
        "localBackends": payload.get("localBackends", [])
    }
    data = json.dumps(req_body).encode("utf-8")

    req = urllib.request.Request(
        url,
        data=data,
        headers={
            "Content-Type": "application/json",
            "X-Agent-Token": token,
            "User-Agent": "SmartLB-Hybrid-Edge-Agent/1.0"
        },
        method="POST"
    )

    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            body = resp.read().decode("utf-8")
            return json.loads(body)
    except urllib.error.HTTPError as e:
        err_body = e.read().decode("utf-8")
        logger.error("Heartbeat rejected HTTP %d: %s", e.code, err_body)
        raise
    except urllib.error.URLError as e:
        logger.error("Heartbeat network error: %s", e.reason)
        raise


def run_agent(args) -> int:
    logger.info("Starting SmartLB Hybrid Edge Agent %s (tenant=%d, site=%s)",
                args.agent_id, args.tenant_id, args.site)
    logger.info("Connecting outbound to control plane: %s", args.endpoint)

    consecutive_errors = 0
    iteration = 0

    while True:
        iteration += 1
        try:
            telemetry = collect_telemetry(mock=args.mock, probe_targets=args.probe_targets)
            logger.info("Probed %d local backends; sending outbound heartbeat...",
                        len(telemetry.get("localBackends", [])))

            if args.mock:
                # In mock mode, if endpoint is not live, simulate successful response
                try:
                    resp = send_heartbeat(args.endpoint, args.tenant_id, args.agent_id, args.token, args.site, telemetry)
                    logger.info("Heartbeat acknowledged: %s", resp)
                except Exception as e:
                    logger.info("[MOCK MODE] Simulating acknowledged heartbeat: status=ONLINE, backends=%d",
                                len(telemetry.get("localBackends", [])))
            else:
                resp = send_heartbeat(args.endpoint, args.tenant_id, args.agent_id, args.token, args.site, telemetry)
                logger.info("Heartbeat acknowledged: %s", resp)

            consecutive_errors = 0
        except Exception as e:
            consecutive_errors += 1
            logger.warning("Heartbeat attempt %d failed: %s", iteration, e)
            if not args.mock and consecutive_errors >= 5:
                logger.error("Exceeded 5 consecutive heartbeat failures. Pausing backoff.")

        if args.once:
            logger.info("Agent ran with --once flag. Exiting cleanly.")
            return 0

        time.sleep(args.interval)


def main():
    parser = argparse.ArgumentParser(description="SmartLB-AI Hybrid On-Premises Edge Agent")
    parser.add_argument("--tenant-id", type=int, default=1, help="Tenant ID")
    parser.add_argument("--agent-id", type=str, default="slb-ag-local-01", help="Agent Identifier")
    parser.add_argument("--token", type=str, default="slb_agent_mock_test_token_1234567890", help="Agent HMAC token")
    parser.add_argument("--site", type=str, default="datacenter-onprem-primary", help="Site / Datacenter label")
    parser.add_argument("--endpoint", type=str, default="http://127.0.0.1:8080", help="SmartLB-AI API endpoint")
    parser.add_argument("--probe-targets", nargs="*", default=["127.0.0.1:8080"], help="Local targets to probe")
    parser.add_argument("--interval", type=int, default=15, help="Heartbeat interval in seconds")
    parser.add_argument("--mock", action="store_true", help="Run with synthetic telemetry for testing/CI")
    parser.add_argument("--once", action="store_true", help="Send single heartbeat and exit")

    args = parser.parse_args()
    return run_agent(args)


if __name__ == "__main__":
    sys.exit(main())
