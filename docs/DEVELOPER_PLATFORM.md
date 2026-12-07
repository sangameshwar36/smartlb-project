# Phase 5.10 — Developer Platform, API Management & Integration Ecosystem

## 1. Executive Summary

SmartLB-AI Phase 5.10 introduces a developer ecosystem for programmatic interaction, infrastructure automation, and third-party webhook integrations:

1. **Dedicated Tenant Developer Portal:** UI in React featuring Getting Started quickstarts, API key management, webhook registration & delivery monitoring, telemetry charts, SDK code snippets, and live activity logs.
2. **Cryptographic API Key Management:**
   - Format: `slb_live_<hex32>` (e.g., `slb_live_a1b2c3d4...`).
   - Plaintext keys are shown **only once** upon generation/rotation.
   - Database stores only the SHA-256 hash (`keyHash`), key prefix for identification (`slb_live_xxxx...`), scopes, expiration timestamp, and revocation status.
   - Dynamic token-bucket rate limiting per key with fallback to subscription plan quotas.
3. **Spring Security API Key Authentication Filter:**
   - Intercepts requests with `X-API-Key` or `Authorization: Bearer slb_live_...`.
   - Validates hash, tenant boundaries, expiration, and rate limits.
   - Populates `SecurityContext` with `ApiKeyPrincipal` and scoped authorities (`SCOPE_WEBSITE_READ`, etc.).
   - Emits rate-limit response headers: `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset` and HTTP 429 `Retry-After`.
4. **Outgoing Webhook Management & Event Dispatch:**
   - Asynchronous dispatch via `CompletableFuture`.
   - Signed using HMAC-SHA256 (`whsec_<hex32>`) with header `X-SmartLB-Signature: t=<timestamp>,v1=<signature>`.
   - 300-second timestamp drift tolerance protecting against replay attacks.
   - Exponential backoff retry logic and manual replay capability.
5. **Hardened SSRF Protection (`WebhookSsrfValidator`):**
   - Rejects loopback addresses (`127.0.0.0/8`, `localhost`, `::1`).
   - Rejects RFC 1918 private subnets (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`).
   - Rejects link-local and cloud metadata endpoints (`169.254.169.254`).
   - Enforces HTTP/HTTPS protocol schemes only.
6. **SDK & Developer Tooling:**
   - Isomorphic JavaScript/TypeScript client SDK (`SmartLbClient`) in `frontend/src/sdk/smartlb-sdk.js`.
   - Built-in static cryptographic webhook signature verifier (`SmartLbClient.verifyWebhookSignature`).
   - Multi-language integration examples: cURL, JavaScript, Python, Java.
   - Automated OpenAPI 3.0 specification endpoint (`/api/v1/tenants/{tenantId}/developer/openapi.json`).

---

## 2. API Key Authentication & Scopes

### Header Specification
Clients can authenticate via either:
- Custom Header: `X-API-Key: slb_live_...`
- Authorization Header: `Authorization: Bearer slb_live_...`

### Supported Scopes
| Scope | Description |
|---|---|
| `WEBSITE_READ` | Read access to websites and their configurations |
| `WEBSITE_WRITE` | Create, update, and delete websites |
| `BACKEND_READ` | Read access to backend server pools and health status |
| `BACKEND_WRITE` | Register, update weights, toggle status, and delete backend instances |
| `ANALYTICS_READ` | Read access to latency, throughput, and error telemetry |
| `ROUTING_READ` | Read access to active routing policies and algorithms |
| `ROUTING_WRITE` | Modify traffic distribution policies (Round Robin, Least Connections, etc.) |
| `SCALING_READ` | Read access to predictive autoscaling status and historical scaling actions |
| `SCALING_WRITE` | Trigger manual scaling or modify autoscaling threshold policies |
| `BILLING_READ` | Read access to tenant invoices, usage meters, and quota status |

---

## 3. Webhook Delivery System

### Supported Event Types
1. `backend.health.changed`: Backend instance transitioned between healthy/unhealthy.
2. `backend.failed`: Backend failure detected by active health check.
3. `backend.recovered`: Backend successfully restored to service.
4. `website.created`: New tenant domain registered.
5. `website.updated`: Load balancing policy or target changed.
6. `routing.strategy.changed`: Active traffic distribution algorithm altered.
7. `scaling.started`: Predictive or reactive autoscaling triggered.
8. `scaling.completed`: Scaling action finalized and healthy backends added.
9. `scaling.failed`: Scaling action failed or timed out.
10. `security.alert.created`: High severity anomaly or suspicious activity detected.
11. `billing.payment.succeeded`: Invoice processed successfully.
12. `billing.payment.failed`: Invoice payment failed.

### HMAC Signature Verification
Payloads are signed using HMAC-SHA256 with the subscription's secret (`whsec_...`):

Header sent:
```http
X-SmartLB-Signature: t=1731490800,v1=5d41402abc4b2a76b9719d911017c592
```

Verification Algorithm:
1. Extract `t` (timestamp) and `v1` (signature) from `X-SmartLB-Signature`.
2. Check `abs(current_time - t) <= 300` to prevent replay attacks.
3. Compute `HMAC-SHA256(secret, "${t}.${payload}")`.
4. Perform constant-time hex comparison against `v1`.

---

## 4. REST API Endpoints

### API Keys
- `GET /api/v1/tenants/{tenantId}/api-keys`: List tenant API keys (paginated).
- `POST /api/v1/tenants/{tenantId}/api-keys`: Generate key (returns raw key once).
- `DELETE /api/v1/tenants/{tenantId}/api-keys/{id}`: Instantly revoke key.
- `POST /api/v1/tenants/{tenantId}/api-keys/{id}/rotate`: Rotate key secret.

### Webhooks
- `GET /api/v1/tenants/{tenantId}/webhooks`: List webhook endpoints.
- `POST /api/v1/tenants/{tenantId}/webhooks`: Create endpoint (returns raw secret once).
- `PUT /api/v1/tenants/{tenantId}/webhooks/{id}`: Update endpoint configuration.
- `DELETE /api/v1/tenants/{tenantId}/webhooks/{id}`: Delete webhook.
- `POST /api/v1/tenants/{tenantId}/webhooks/{id}/test`: Dispatch test ping event.
- `GET /api/v1/tenants/{tenantId}/webhooks/deliveries`: Query webhook delivery logs.
- `POST /api/v1/tenants/{tenantId}/webhooks/deliveries/{id}/retry`: Manually re-dispatch delivery.

### Developer Portal Telemetry & Spec
- `GET /api/v1/tenants/{tenantId}/developer/analytics`: Aggregated API usage & error metrics.
- `GET /api/v1/tenants/{tenantId}/developer/usage-logs`: Real-time API invocation log.
- `GET /api/v1/tenants/{tenantId}/developer/openapi.json`: OpenAPI 3.0 specification.

---

## 5. Verification & Test Metrics

- **Backend Tests:** 384 passed across all modules (26 Phase 5.10 tests covering repositories, services, HMAC signature verification, SSRF protection, rate limiting, and controllers).
- **Frontend Tests:** 42 passed across 13 suites (including `DeveloperPortal.test.jsx` covering API keys, webhooks, SDK, and telemetry).
- **Frontend Production Build:** Vite build completed in 267ms with zero errors.
- **Backward Compatibility:** 100% maintained with Phases 1 through 5.9.

