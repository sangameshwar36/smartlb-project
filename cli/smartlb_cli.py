#!/usr/bin/env python3
"""
SmartLB-AI Official Developer CLI (`smartlb-cli`)
Zero-dependency command line interface and SDK client for SmartLB-AI LBaaS platform.
Supports HMAC-SHA256 request authentication, declarative IaC manifest plan/apply,
canary management, and offline simulation mode.
"""

import argparse
import hashlib
import hmac
import json
import os
import sys
import time
from pathlib import Path
from urllib import error, request

CONFIG_DIR = Path.home() / ".smartlb"
CONFIG_FILE = CONFIG_DIR / "config.json"
DEFAULT_URL = os.environ.get("SMARTLB_API_URL", "http://localhost:8080/api/v1")
DEFAULT_TENANT_ID = int(os.environ.get("SMARTLB_TENANT_ID", "1"))


def get_stored_config():
    if CONFIG_FILE.exists():
        try:
            with open(CONFIG_FILE, "r") as f:
                return json.load(f)
        except Exception:
            pass
    return {}


def save_stored_config(cfg):
    CONFIG_DIR.mkdir(parents=True, exist_ok=True)
    with open(CONFIG_FILE, "w") as f:
        json.dump(cfg, f, indent=2)


def compute_hmac_signature(payload_str, secret):
    """Compute HMAC-SHA256 signature compatible with WebhookSignatureService."""
    t = int(time.time())
    data = f"{t}.{payload_str}".encode("utf-8")
    sig = hmac.new(secret.encode("utf-8"), data, hashlib.sha256).hexdigest()
    return f"t={t},v1={sig}"


calculate_hmac_signature = compute_hmac_signature


def make_request(method, endpoint, body=None, args=None):
    """Executes HTTP request to SmartLB-AI API with HMAC/API-Key headers."""
    cfg = get_stored_config()
    api_url = getattr(args, "api_url", None) or cfg.get("api_url") or DEFAULT_URL
    api_key = getattr(args, "api_key", None) or cfg.get("api_key") or os.environ.get("SMARTLB_API_KEY", "")
    api_secret = getattr(args, "api_secret", None) or cfg.get("api_secret") or os.environ.get("SMARTLB_API_SECRET", "")

    # Offline / Mock Mode Handler
    if getattr(args, "mock", False) or getattr(args, "offline", False):
        return handle_mock_request(method, endpoint, body)

    url = f"{api_url.rstrip('/')}/{endpoint.lstrip('/')}"
    headers = {"Content-Type": "application/json", "User-Agent": "smartlb-cli/1.0.0"}

    if api_key:
        headers["X-API-Key"] = api_key
        headers["Authorization"] = f"Bearer {api_key}"

    payload_str = ""
    data_bytes = None
    if body is not None:
        payload_str = json.dumps(body)
        data_bytes = payload_str.encode("utf-8")

    if api_secret:
        headers["X-SmartLB-Signature"] = compute_hmac_signature(payload_str, api_secret)

    req = request.Request(url, data=data_bytes, headers=headers, method=method)
    try:
        with request.urlopen(req, timeout=15) as resp:
            content = resp.read().decode("utf-8")
            if content:
                return json.loads(content)
            return {"status": resp.status, "message": "Success"}
    except error.HTTPError as e:
        err_msg = e.read().decode("utf-8")
        try:
            err_json = json.loads(err_msg)
            print(f"Error ({e.code}): {err_json.get('message', err_msg)}", file=sys.stderr)
        except Exception:
            print(f"Error ({e.code}): {err_msg}", file=sys.stderr)
        sys.exit(1)
    except Exception as e:
        print(f"Connection failed to {url}: {e}", file=sys.stderr)
        sys.exit(1)


def handle_mock_request(method, endpoint, body=None):
    """Provides deterministic responses in --mock / --offline mode."""
    if "iac/plan" in endpoint:
        create_count = len(body.get("spec", {}).get("websites", [])) if body else 1
        return {
            "tenantId": 1,
            "driftDetected": True,
            "summary": {
                "createCount": create_count,
                "updateCount": 0,
                "deleteCount": 0,
                "noChangeCount": 0
            },
            "changes": [
                {
                    "resourceType": "WEBSITE",
                    "resourceName": "Mock Storefront",
                    "action": "CREATE",
                    "details": "New website to be created (mock mode)"
                }
            ]
        }
    elif "iac/apply" in endpoint:
        return {
            "tenantId": 1,
            "appliedAt": "2026-11-24T12:00:00Z",
            "success": True,
            "websitesReconciled": 1,
            "backendsReconciled": 2,
            "edgeRulesReconciled": 1,
            "message": "Declarative manifest successfully applied (mock mode)"
        }
    elif "iac/export" in endpoint:
        return {
            "version": "smartlb.ai/v1alpha1",
            "kind": "TenantConfiguration",
            "metadata": {"tenantId": 1, "name": "Mock Export"},
            "spec": {
                "websites": [
                    {
                        "name": "Production Store",
                        "domain": "store.acme.corp",
                        "status": "ACTIVE",
                        "routingPolicy": {"algorithm": "ROUND_ROBIN"},
                        "backends": [
                            {"name": "mock-backend-1", "host": "10.0.1.10", "port": 8080, "weight": 100, "enabled": True}
                        ]
                    }
                ]
            }
        }
    elif "canary" in endpoint:
        return {
            "websiteId": 1,
            "canaryEnabled": True,
            "trafficWeight": 20,
            "stableRevision": "v1.4.0",
            "canaryRevision": "v1.5.0-rc1",
            "errorRateDelta": 0.05,
            "p99LatencyDeltaMs": 4.2,
            "status": "HEALTHY_EVALUATING"
        }
    elif "websites" in endpoint:
        return [
            {"id": 1, "name": "Storefront", "domain": "store.acme.corp", "status": "ACTIVE"},
            {"id": 2, "name": "API Gateway", "domain": "api.acme.corp", "status": "ACTIVE"}
        ]
    elif "backends" in endpoint:
        return [
            {"id": 101, "name": "store-us-1", "host": "10.0.1.10", "port": 8080, "healthStatus": "HEALTHY"},
            {"id": 102, "name": "store-us-2", "host": "10.0.1.11", "port": 8080, "healthStatus": "HEALTHY"}
        ]
    return {"message": "Mock response", "endpoint": endpoint, "method": method}


# ==========================================
# CLI Command Implementations
# ==========================================

def cmd_auth(args):
    cfg = get_stored_config()
    if args.action == "login":
        if args.api_key:
            cfg["api_key"] = args.api_key
        if args.api_secret:
            cfg["api_secret"] = args.api_secret
        if args.api_url:
            cfg["api_url"] = args.api_url
        if args.tenant_id:
            cfg["tenant_id"] = args.tenant_id
        save_stored_config(cfg)
        print("Successfully saved SmartLB-AI CLI credentials in ~/.smartlb/config.json")
    elif args.action == "status":
        key = cfg.get("api_key", "Not configured")
        masked_key = key[:12] + "..." if len(key) > 12 else key
        print(f"API URL:   {cfg.get('api_url', DEFAULT_URL)}")
        print(f"Tenant ID: {cfg.get('tenant_id', DEFAULT_TENANT_ID)}")
        print(f"API Key:   {masked_key}")


def cmd_websites(args):
    tenant_id = args.tenant_id or get_stored_config().get("tenant_id", DEFAULT_TENANT_ID)
    data = make_request("GET", f"tenants/{tenant_id}/websites", args=args)
    if args.json:
        print(json.dumps(data, indent=2))
        return
    print(f"\n{'ID':<6} {'NAME':<24} {'DOMAIN':<30} {'STATUS':<10}")
    print("-" * 72)
    for w in (data if isinstance(data, list) else data.get("content", [])):
        print(f"{w.get('id', '-'):<6} {w.get('name', '-'):<24} {w.get('domain', '-'):<30} {w.get('status', 'ACTIVE'):<10}")


def cmd_backends(args):
    tenant_id = args.tenant_id or get_stored_config().get("tenant_id", DEFAULT_TENANT_ID)
    data = make_request("GET", f"tenants/{tenant_id}/servers/health", args=args)
    if args.json:
        print(json.dumps(data, indent=2))
        return
    print(f"\n{'ID':<6} {'NAME':<20} {'HOST:PORT':<26} {'HEALTH':<12}")
    print("-" * 66)
    for s in (data if isinstance(data, list) else data.get("content", [])):
        hp = f"{s.get('host', '-')}:{s.get('port', '-')}"
        print(f"{s.get('id', '-'):<6} {s.get('name', '-'):<20} {hp:<26} {s.get('healthStatus', 'HEALTHY'):<12}")


def cmd_plan(args):
    tenant_id = args.tenant_id or get_stored_config().get("tenant_id", DEFAULT_TENANT_ID)
    if not os.path.exists(args.file):
        print(f"Error: manifest file '{args.file}' not found", file=sys.stderr)
        sys.exit(1)

    with open(args.file, "r") as f:
        manifest = json.load(f)

    result = make_request("POST", f"tenants/{tenant_id}/iac/plan", body=manifest, args=args)
    if args.json:
        print(json.dumps(result, indent=2))
        return

    summary = result.get("summary", {})
    drift = result.get("driftDetected", False)

    print("\n" + "=" * 65)
    print("      SMARTLB-AI DECLARATIVE INFRASTRUCTURE PLAN RESULT         ")
    print("=" * 65)
    print(f"Drift Status: {'DRIFT DETECTED' if drift else 'NO DRIFT (IN SYNC)'}")
    print(f"Plan Summary: +{summary.get('createCount', 0)} to add, ~{summary.get('updateCount', 0)} to change, -{summary.get('deleteCount', 0)} to destroy, {summary.get('noChangeCount', 0)} unchanged\n")

    changes = result.get("changes", [])
    if changes:
        print(f"{'ACTION':<15} {'RESOURCE TYPE':<16} {'RESOURCE NAME':<34}")
        print("-" * 65)
        for c in changes:
            symbol = "+" if c.get("action") == "CREATE" else ("~" if c.get("action") == "UPDATE" else ("-" if "DELETE" in c.get("action") else "="))
            print(f"{symbol} {c.get('action', ''):<13} {c.get('resourceType', ''):<16} {c.get('resourceName', ''):<34}")
    print("=" * 65 + "\n")


def cmd_apply(args):
    tenant_id = args.tenant_id or get_stored_config().get("tenant_id", DEFAULT_TENANT_ID)
    if not os.path.exists(args.file):
        print(f"Error: manifest file '{args.file}' not found", file=sys.stderr)
        sys.exit(1)

    with open(args.file, "r") as f:
        manifest = json.load(f)

    result = make_request("POST", f"tenants/{tenant_id}/iac/apply", body=manifest, args=args)
    if args.json:
        print(json.dumps(result, indent=2))
        return

    print("\n" + "=" * 65)
    print("      SMARTLB-AI DECLARATIVE RECONCILIATION RESULT              ")
    print("=" * 65)
    print(f"Status:   {'SUCCESS' if result.get('success') else 'FAILED'}")
    print(f"Websites: {result.get('websitesReconciled', 0)} reconciled")
    print(f"Backends: {result.get('backendsReconciled', 0)} reconciled")
    print(f"Rules:    {result.get('edgeRulesReconciled', 0)} reconciled")
    print(f"Message:  {result.get('message', '')}")
    print("=" * 65 + "\n")


def cmd_export(args):
    tenant_id = args.tenant_id or get_stored_config().get("tenant_id", DEFAULT_TENANT_ID)
    manifest = make_request("GET", f"tenants/{tenant_id}/iac/export", args=args)

    if args.out:
        with open(args.out, "w") as f:
            json.dump(manifest, f, indent=2)
        print(f"Exported live declarative manifest to: {args.out}")
    else:
        print(json.dumps(manifest, indent=2))


def cmd_canary(args):
    tenant_id = args.tenant_id or get_stored_config().get("tenant_id", DEFAULT_TENANT_ID)
    website_id = args.website_id or 1

    if args.action == "status":
        data = make_request("GET", f"canary/{website_id}", args=args)
        if args.json:
            print(json.dumps(data, indent=2))
            return
        print(f"\nCanary Status for Website {website_id}:")
        print(f"  Traffic Split:  {data.get('trafficWeight', 0)}% Canary / {100 - data.get('trafficWeight', 0)}% Stable")
        print(f"  Canary Version: {data.get('canaryRevision', 'N/A')}")
        print(f"  Stable Version: {data.get('stableRevision', 'N/A')}")
        print(f"  Health State:   {data.get('status', 'HEALTHY')}")
    elif args.action == "promote":
        weight = args.weight if args.weight is not None else 50
        body = {"websiteId": website_id, "trafficWeight": weight}
        data = make_request("POST", f"canary/{website_id}/promote", body=body, args=args)
        print(f"Canary promoted to weight: {weight}%. Message: {data.get('message', 'Promoted')}")
    elif args.action == "abort":
        data = make_request("POST", f"canary/{website_id}/abort", body={}, args=args)
        print(f"Canary emergency rollback triggered: traffic restored to 100% stable. {data.get('message', '')}")


def main():
    common_parser = argparse.ArgumentParser(add_help=False)
    common_parser.add_argument("--api-url", help="Override SmartLB-AI API URL")
    common_parser.add_argument("--api-key", help="API Key for HMAC authentication (slb_live_...)")
    common_parser.add_argument("--api-secret", help="API Secret for request signing")
    common_parser.add_argument("--tenant-id", type=int, help="Target tenant ID (defaults to 1)")
    common_parser.add_argument("--mock", "--offline", action="store_true", help="Run in deterministic offline simulation mode")
    common_parser.add_argument("--json", action="store_true", help="Output raw JSON")

    parser = argparse.ArgumentParser(
        prog="smartlb-cli",
        description="SmartLB-AI Official Developer CLI — Declarative GitOps, API Keys & Traffic Management",
        parents=[common_parser]
    )

    subparsers = parser.add_subparsers(dest="subcommand", required=True)

    # Auth
    p_auth = subparsers.add_parser("auth", parents=[common_parser], help="Manage CLI credentials and configuration")
    p_auth.add_argument("action", choices=["login", "status"])

    # Websites
    p_web = subparsers.add_parser("websites", parents=[common_parser], help="Manage websites")
    p_web.add_argument("action", choices=["list"])

    # Backends
    p_back = subparsers.add_parser("backends", parents=[common_parser], help="Manage backend server pools")
    p_back.add_argument("action", choices=["health"])

    # Declarative IaC (plan, apply, export)
    p_plan = subparsers.add_parser("plan", parents=[common_parser], help="Dry-run diff of declarative configuration manifest")
    p_plan.add_argument("-f", "--file", required=True, help="Path to declarative manifest JSON")

    p_apply = subparsers.add_parser("apply", parents=[common_parser], help="Reconcile declarative configuration manifest")
    p_apply.add_argument("-f", "--file", required=True, help="Path to declarative manifest JSON")

    p_export = subparsers.add_parser("export", parents=[common_parser], help="Export live tenant configuration as declarative manifest")
    p_export.add_argument("-o", "--out", help="Output file path (prints to stdout if omitted)")

    # Canary
    p_canary = subparsers.add_parser("canary", parents=[common_parser], help="Canary deployment traffic controls")
    p_canary.add_argument("action", choices=["status", "promote", "abort"])
    p_canary.add_argument("--website-id", type=int, default=1, help="Target website ID")
    p_canary.add_argument("--weight", type=int, help="Canary weight percentage (0-100)")

    args = parser.parse_args()

    if args.subcommand == "auth":
        cmd_auth(args)
    elif args.subcommand == "websites":
        cmd_websites(args)
    elif args.subcommand == "backends":
        cmd_backends(args)
    elif args.subcommand == "plan":
        cmd_plan(args)
    elif args.subcommand == "apply":
        cmd_apply(args)
    elif args.subcommand == "export":
        cmd_export(args)
    elif args.subcommand == "canary":
        cmd_canary(args)


if __name__ == "__main__":
    main()
