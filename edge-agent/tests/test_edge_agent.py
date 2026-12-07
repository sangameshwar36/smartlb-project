#!/usr/bin/env python3
"""
Unit tests for SmartLB-AI Hybrid On-Premises Edge Agent.
Zero third-party dependencies — relies entirely on Python standard library unittest.
"""

import unittest
from unittest.mock import patch, MagicMock
import io
import sys
import os

# Ensure edge-agent directory is on path
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))

from smartlb_edge_agent import (
    probe_local_backend,
    collect_telemetry,
    send_heartbeat,
    run_agent,
    main
)


class TestHybridEdgeAgent(unittest.TestCase):

    def test_collect_telemetry_mock(self):
        """Validates synthetic telemetry generation for offline testing."""
        telemetry = collect_telemetry(mock=True)
        self.assertIn("cpuUtilizationPct", telemetry)
        self.assertIn("memoryUtilizationPct", telemetry)
        self.assertIn("localBackends", telemetry)
        self.assertEqual(len(telemetry["localBackends"]), 3)
        self.assertTrue(all(b["healthy"] for b in telemetry["localBackends"]))

    def test_probe_local_backend_success(self):
        """Tests probe_local_backend when TCP socket connect succeeds."""
        with patch("socket.create_connection") as mock_conn:
            mock_conn.return_value.__enter__.return_value = MagicMock()
            result = probe_local_backend("192.168.1.50:8080")
            self.assertEqual(result["host"], "192.168.1.50")
            self.assertEqual(result["port"], 8080)
            self.assertTrue(result["healthy"])
            self.assertGreaterEqual(result["latencyMs"], 0.0)

    def test_probe_local_backend_failure(self):
        """Tests probe_local_backend when TCP socket connect throws an exception."""
        with patch("socket.create_connection", side_effect=ConnectionRefusedError("Connection refused")):
            result = probe_local_backend("192.168.1.50:8080")
            self.assertEqual(result["host"], "192.168.1.50")
            self.assertEqual(result["port"], 8080)
            self.assertFalse(result["healthy"])
            self.assertEqual(result["latencyMs"], 0.0)

    @patch("urllib.request.urlopen")
    def test_send_heartbeat_success(self, mock_urlopen):
        """Tests outbound HTTPS heartbeat serialization and dispatch."""
        mock_response = MagicMock()
        mock_response.read.return_value = b'{"agentIdentifier":"slb-ag-01","status":"ONLINE","nextHeartbeatIntervalSec":15}'
        mock_response.__enter__.return_value = mock_response
        mock_urlopen.return_value = mock_response

        telemetry = {
            "cpuUtilizationPct": 25.0,
            "memoryUtilizationPct": 55.0,
            "localBackends": [{"host": "10.0.0.1", "port": 80, "healthy": True, "latencyMs": 2.5}]
        }

        resp = send_heartbeat(
            endpoint="http://127.0.0.1:8080",
            tenant_id=1,
            agent_id="slb-ag-01",
            token="slb_agent_mock_test_token_1234567890",
            site="us-west-onprem",
            payload=telemetry
        )

        self.assertEqual(resp["agentIdentifier"], "slb-ag-01")
        self.assertEqual(resp["status"], "ONLINE")
        self.assertEqual(resp["nextHeartbeatIntervalSec"], 15)

    def test_run_agent_once_mock(self):
        """Validates agent execution with --mock and --once flags."""
        class Args:
            tenant_id = 1
            agent_id = "slb-ag-test"
            token = "slb_agent_test"
            site = "dc-1"
            endpoint = "http://127.0.0.1:8080"
            probe_targets = ["127.0.0.1:8080"]
            interval = 1
            mock = True
            once = True

        exit_code = run_agent(Args())
        self.assertEqual(exit_code, 0)


if __name__ == "__main__":
    unittest.main()
