# SmartLB-AI: Programmable L7 Edge Rules Engine, Custom Rate-Limit Buckets & Bot Fingerprinting (Phase 7.2)

## 1. Executive Architecture Overview

In **SmartLB-AI Phase 7.2**, the reverse proxy ingress data plane is upgraded with a high-throughput, programmable **Layer 7 Edge Rules Engine**, tenant-scoped **Token-Bucket Rate Limiter**, and **Bot Fingerprint Analyzer**.

Prior to upstream load balancing and reverse proxy forwarding, every incoming HTTP request passes through an in-memory, priority-ordered rule evaluation pipeline:

```
[ Incoming Client Request ]
             │
             ▼
   [ Resolve Website & Tenant ]
             │
             ▼
   [ Bot Fingerprint Analyzer ] ────► Computes threat score (0-100), risk tier, bot type
             │
             ▼
   [ EdgeRuleService.evaluateRules() ]
             │
     ┌───────┴───────┬──────────────┬───────────────┬───────────────┐
     ▼               ▼              ▼               ▼               ▼
  [ BLOCK ]    [ RATE_LIMIT ]  [ CHALLENGE ]   [ TRANSFORM ]    [ ALLOW ]
   403/400       Token-Bucket      CAPTCHA      Inject/Remove   Pass to Upstream
  Custom JSON     429 + Headers   Token Req      Rewrite Path   Load Balancer
```

---

## 2. Programmable L7 Match Conditions & Rule Actions

### 2.1 Match Criteria

Each tenant-scoped rule supports multi-dimensional, composable match criteria:
1. **URI Path Pattern**: Supports `PREFIX` (e.g. `/api/v1/*`), `EXACT` (e.g. `/login`), or `REGEX` (e.g. `^/users/[0-9]+/secret$`).
2. **HTTP Method**: Specific verb (`GET`, `POST`, `PUT`, `DELETE`, `PATCH`) or `ALL`.
3. **Client IP / CIDR Subnet**: Exact IP match or bitmask subnet matching (e.g. `10.0.0.0/24`, `198.51.100.0/28`).
4. **Geo-Country**: Ingress IP country header matching (`CF-IPCountry`, `X-Country-Code`).
5. **Header Conditions**: Specific header key presence and pattern substring matching.
6. **Query Parameters**: Key presence and pattern match.

### 2.2 Rule Actions

| Action | HTTP Status | Behavior |
| :--- | :---: | :--- |
| `ALLOW` | - | Explicit whitelist; short-circuits rule evaluation and forwards upstream. |
| `BLOCK` | 400 - 451 | Rejects request with tenant-configurable status code (default `403`) and JSON payload. |
| `CHALLENGE` | 403 | Returns cryptographic CAPTCHA / bot token challenge challenge payload. |
| `RATE_LIMIT` | 429 | Decrements tenant token bucket; if exhausted, returns 429 with standard headers. |
| `TRANSFORM` | Forwarded | Mutates request before forwarding: injects custom upstream headers, strips client headers, or rewrites request URI path. |

---

## 3. High-Concurrency Token-Bucket Rate Limiter

The `TokenBucketRateLimiterService` provides sub-millisecond per-route rate limiting:
- **Refill Algorithm**: Continuous nano-second refill math:
  $$\text{tokens} = \min\left(\text{maxTokens}, \text{tokens} + \Delta t \cdot \text{refillRate}\right)$$
- **Standard HTTP Headers**:
  - `X-RateLimit-Limit`: Maximum bucket capacity.
  - `X-RateLimit-Remaining`: Tokens currently remaining in the bucket.
  - `X-RateLimit-Reset`: Seconds until full bucket regeneration.
  - `Retry-After`: Milliseconds/seconds to backoff when rejected with HTTP 429.
- **Resilience**: Redis distributed rate limiting with automatic, thread-safe `ConcurrentHashMap` atomic fallback.

---

## 4. Bot Fingerprint Analyzer

The `BotFingerprintAnalyzer` evaluates incoming requests across 4 dimensions, producing a risk score between $0$ and $100$:

1. **User-Agent Signatures**:
   - Automated Exploit Scanners: `sqlmap`, `nikto`, `masscan`, `nmap`, `zgrab` ($\to \text{Score } 90\text{--}95$, High Risk).
   - Headless Automation: `HeadlessChrome`, `Playwright`, `Puppeteer`, `PhantomJS` ($\to \text{Score } 80$, High Risk).
   - Scripting HTTP Clients: `curl`, `python-requests`, `Go-http-client`, `wget` ($\to \text{Score } 45$, Medium Risk).
2. **Header Heuristics**: Missing `Accept-Language` or `Accept-Encoding` on browser-like User-Agents indicates forged clients.
3. **Sensitive Endpoint Targets**: Automated probes targeting `/.env`, `/wp-admin`, `/.git`, or `/actuator` trigger elevated bot scores.
4. **IP Burst Frequency**: Rapid sequential bursts from non-browser clients escalate risk.

---

## 5. Security & Isolation Controls

1. **Tenant IDOR Protection**: All REST operations strictly invoke `tenantAccessValidator.verifyTenantAccess(tenantId)` to prevent cross-tenant mutations.
2. **Audit Logging**: Every rule creation, update, and deletion is recorded to the immutable `AuditLoggingService` with `AuditCategory.SECURITY`.
3. **Sub-Millisecond In-Memory Caching**: `activeRulesCache` maintains active rules per website in local memory, invalidated immediately upon mutation.

---

## 6. REST API Reference

All endpoints are prefixed with `/api/v1/tenants/{tenantId}/websites/{websiteId}/edge-rules` and secured with `@PreAuthorize`:

| Method | Path | RBAC Role | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/` | `CUSTOMER`, `ADMIN` | List all edge rules ordered by priority. |
| `POST` | `/` | `ADMIN` | Create a new edge rule. |
| `PUT` | `/{ruleId}` | `ADMIN` | Update an existing edge rule. |
| `DELETE` | `/{ruleId}` | `ADMIN` | Delete an edge rule. |
| `POST` | `/test-evaluate` | `CUSTOMER`, `ADMIN` | Dry-run candidate request simulation. |
| `GET` | `/bot-stats` | `CUSTOMER`, `ADMIN` | Ingress bot telemetry & blocked counts. |

---

## 7. Frontend Edge Rules Studio (`/edge-rules`)

The React management UI provides:
- **Priority-Ordered Pipeline Table**: Real-time hit counters, action badges, status toggles, and priority ordering.
- **Rule Builder Modal**: Interactive form for CIDR subnets, match conditions, rate limit bursts, and path transformations.
- **Dry-Run Request Simulator**: Interactive testing console allowing engineers to simulate requests (Method, Path, IP, User-Agent) and inspect the rule match, bot score, and transformed headers before enabling rules in production.
