#!/usr/bin/env python3
"""
Unit tests for SmartLB-AI CLI (`smartlb-cli`)
Uses standard library `unittest` only.
"""

import hashlib
import hmac
import json
import os
import subprocess
import sys
import unittest
from pathlib import Path

# Add cli directory to sys.path
CLI_DIR = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(CLI_DIR))

import smartlb_cli


class TestSmartLbCli(unittest.TestCase):

    def test_hmac_signature_generation(self):
        secret = "super-secret-key-12345"
        payload = '{"event":"backend.unhealthy","host":"10.0.1.10"}'
        sig_header = smartlb_cli.compute_hmac_signature(payload, secret)

        self.assertTrue(sig_header.startswith("t="))
        self.assertIn(",v1=", sig_header)

        parts = sig_header.split(",")
        timestamp = parts[0].split("=")[1]
        v1_sig = parts[1].split("=")[1]

        # Verify manual recalculation
        expected_data = f"{timestamp}.{payload}".encode("utf-8")
        expected_sig = hmac.new(secret.encode("utf-8"), expected_data, hashlib.sha256).hexdigest()
        self.assertEqual(v1_sig, expected_sig)

    def test_mock_plan_execution(self):
        body = {
            "version": "smartlb.ai/v1alpha1",
            "kind": "TenantConfiguration",
            "spec": {"websites": [{"name": "Test Web", "domain": "test.com"}]}
        }
        res = smartlb_cli.handle_mock_request("POST", "tenants/1/iac/plan", body)

        self.assertIn("driftDetected", res)
        self.assertTrue(res["driftDetected"])
        self.assertEqual(res["summary"]["createCount"], 1)
        self.assertEqual(len(res["changes"]), 1)

    def test_mock_apply_execution(self):
        res = smartlb_cli.handle_mock_request("POST", "tenants/1/iac/apply", {})

        self.assertTrue(res["success"])
        self.assertEqual(res["websitesReconciled"], 1)
        self.assertIn("successfully applied", res["message"])

    def test_mock_export_execution(self):
        res = smartlb_cli.handle_mock_request("GET", "tenants/1/iac/export")

        self.assertEqual(res["version"], "smartlb.ai/v1alpha1")
        self.assertEqual(res["kind"], "TenantConfiguration")
        self.assertIn("spec", res)
        self.assertIn("websites", res["spec"])

    def test_mock_canary_status(self):
        res = smartlb_cli.handle_mock_request("GET", "canary/1")

        self.assertEqual(res["trafficWeight"], 20)
        self.assertTrue(res["canaryEnabled"])
        self.assertEqual(res["status"], "HEALTHY_EVALUATING")

    def test_cli_runner_offline_mode(self):
        script_path = CLI_DIR / "smartlb_cli.py"
        manifest_path = Path(__file__).resolve().parent.parent.parent / "smartlb-manifest.example.json"

        # Test plan in mock mode
        cmd = [sys.executable, str(script_path), "plan", "-f", str(manifest_path), "--mock", "--json"]
        proc = subprocess.run(cmd, capture_output=True, text=True)
        self.assertEqual(proc.returncode, 0, f"Error: {proc.stderr}")
        data = json.loads(proc.stdout)
        self.assertIn("summary", data)

        # Test export in mock mode
        cmd_export = [sys.executable, str(script_path), "export", "--mock"]
        proc_export = subprocess.run(cmd_export, capture_output=True, text=True)
        self.assertEqual(proc_export.returncode, 0)
        data_export = json.loads(proc_export.stdout)
        self.assertEqual(data_export["version"], "smartlb.ai/v1alpha1")


if __name__ == "__main__":
    unittest.main()
