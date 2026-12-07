# SmartLB-AI: Developer Ecosystem, CLI & Declarative IaC

## Overview

Phase 7.5 establishes the official developer ecosystem for SmartLB-AI, enabling GitOps-driven load balancing, zero-dependency CLI tooling, and interactive developer sandboxing.

---

## 1. Declarative Infrastructure-as-Code (IaC) Engine

SmartLB-AI introduces a declarative configuration format (`TenantConfiguration`) allowing tenants to define websites, upstream backends, routing algorithms, streaming protocol capabilities, and L7 edge rules as code.

### Manifest Schema (`TenantConfiguration`)

```json
{
  "$schema": "smartlb.ai/v1alpha1",
  "version": "smartlb.ai/v1alpha1",
  "kind": "TenantConfiguration",
  "metadata": {
    "tenantId": 1,
    "environment": "production",
    "lastModified": "2026-11-24T12:00:00Z"
  },
  "spec": {
    "websites": [
      {
        "name": "Production Storefront",
        "domain": "store.example.com",
        "description": "Primary e-commerce edge gateway",
        "primaryPort": 443,
        "streamingProtocols": {
          "allowWebSockets": true,
          "allowSseStreaming": true,
          "allowGrpcHttp2": true
        },
        "routingPolicy": {
          "algorithm": "WEIGHTED_RESPONSE_TIME",
          "enableAiPrediction": true,
          "shadowTrafficPercent": 10
        },
        "backends": [
          {
            "name": "store-us-east",
            "host": "us-east.internal.corp",
            "port": 8080,
            "weight": 80,
            "enabled": true
          },
          {
            "name": "store-eu-central",
            "host": "eu-central.internal.corp",
            "port": 8080,
            "weight": 20,
            "enabled": true
          }
        ],
        "edgeRules": [
          {
            "name": "Rate-limit API search",
            "pathPattern": "/api/v1/search/*",
            "matchType": "PREFIX",
            "action": "RATE_LIMIT",
            "rateLimitRps": 20.0,
            "rateLimitBurst": 40,
            "priority": 10,
            "enabled": true
          }
        ]
      }
    ]
  }
}
```

### Core API Endpoints

- `POST /api/v1/tenants/{tenantId}/iac/plan`
  - Computes dry-run diff between submitted manifest and live infrastructure state.
  - Returns actions: `CREATE`, `UPDATE`, `NO_CHANGE`, `DELETE_PREVIEW`.
  - Zero database mutations.
- `POST /api/v1/tenants/{tenantId}/iac/apply`
  - Atomically reconciles websites, routing policies, backends, and edge rules in a single transaction.
  - Enforces `TargetSecurityValidator` SSRF protection across all upstream backend targets.
  - Emits immutable audit log with `AuditCategory.DEPLOYMENT` and action `IAC_MANIFEST_APPLIED`.
- `GET /api/v1/tenants/{tenantId}/iac/export`
  - Exports tenant's current live state into a clean, portable manifest.
  - Automatically strips database IDs and secrets for Git commit safety.

---

## 2. Official `smartlb-cli` Tool

The SmartLB-AI CLI is a zero-dependency Python 3 utility (`cli/smartlb_cli.py` and `./scripts/smartlb-cli`) designed for local developer workflows and CI/CD pipelines.

### Key Capabilities

1. **Authentication & Profile Management**:
   ```bash
   smartlb-cli auth login --api-key slb_live_... --api-secret whsec_... --api-url https://api.smartlb.ai/api/v1 --tenant-id 1
   smartlb-cli auth status
   ```
2. **Infrastructure-as-Code Planning & Reconciliation**:
   ```bash
   # Dry-run plan with colored diff output
   smartlb-cli plan -f smartlb-manifest.json

   # Apply configuration
   smartlb-cli apply -f smartlb-manifest.json

   # Export live cluster state
   smartlb-cli export -o live-manifest.json
   ```
3. **Canary Deployment Control**:
   ```bash
   smartlb-cli canary status --website-id 10
   smartlb-cli canary promote --website-id 10 --weight 50
   smartlb-cli canary abort --website-id 10 --reason "High latency alert"
   ```
4. **Offline / Mock Mode for CI & Testing**:
   ```bash
   smartlb-cli plan -f smartlb-manifest.json --mock --json
   ```

### Request Signing (HMAC-SHA256)

When configured with an API secret, `smartlb-cli` signs outgoing HTTP requests using the canonical header format:
```
X-SmartLB-Signature: t={unix_epoch_timestamp},v1={hex_encoded_hmac_sha256}
```

---

## 3. Terraform Custom Provider Example

A reference implementation for managing SmartLB-AI resources via Terraform is provided in `infra/terraform/examples/tenant-as-code/main.tf`:

```hcl
terraform {
  required_version = ">= 1.5.0"
}

provider "smartlb" {
  api_url   = "https://api.smartlb.ai/api/v1"
  api_key   = var.smartlb_api_key
  tenant_id = var.tenant_id
}

resource "smartlb_declarative_manifest" "production" {
  manifest_file = "${path.module}/smartlb-manifest.json"
}
```

---

## 4. Interactive Developer Sandbox UI

Located at `/developer-sandbox` in the React frontend:

1. **API Key Generator & Scopes**: Generate API keys with configurable rate limits and granular scopes (`WEBSITE_READ`, `BACKEND_READ`, `IAC_APPLY`). One-time secret display safeguard.
2. **Interactive Manifest Editor**: Visual JSON editor with syntax validation, "Export Live State", "Run Dry-Run Plan", and "Apply Manifest".
3. **Plan Diff & Drift Viewer**: Color-coded action badges (`CREATE`, `UPDATE`, `NO_CHANGE`, `DELETE_PREVIEW`) and metric drift summary.
4. **Signed Webhook & Event Sandbox**: Dispatch test event notifications (`backend.unhealthy`, `canary.rollback`, `ml.drift_detected`) and inspect live computed HMAC-SHA256 headers.

---

## 5. Security & Isolation Controls

- **Tenant Isolation**: All IaC operations validate caller membership via `TenantAccessValidator`. Attempting to manage another tenant's domain triggers a `ConflictException` (409).
- **SSRF Shields**: Manifest apply validates all backend destinations via `TargetSecurityValidator`. Addresses resolving to cloud metadata (`169.254.169.254`), loopbacks, or private networks (in production mode) are rejected with `BadRequestException` (400).
- **Audit Trails**: Every `apply` execution creates an immutable record in `AuditLoggingService` with `AuditCategory.DEPLOYMENT`.
