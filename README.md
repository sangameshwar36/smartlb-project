# SmartLB-AI — AI-Driven Multi-Tenant Load Balancer as a Service

SmartLB-AI is a next-generation, AI-driven, multi-tenant Load Balancer as a Service (LBaaS) built on Spring Boot, PostgreSQL, and React.

- **Phase 1**: Project Foundation, Database Integration, Security, and Multi-Tenant Management.
- **Phase 2**: Multi-Tenant Management Platform, Website Management, Backend Server Registration, Routing Policy Configuration, and React Dashboard.
- **Phase 3**: Core Load Balancing Engine, HTTP Reverse Proxy, and Active Backend Health Monitoring.
- **Phase 4**: Real-Time Telemetry, Observability, Metrics Collection, Historical Data, and Monitoring Dashboard.
- **Phase 5.1 - 5.5**: Advanced Telemetry Aggregation, Predictive ML Workload Forecasting, Autonomous Auto-Scaling, Adaptive Rate Limiting & Enterprise UI.
- **Phase 5.6 - 5.10**: Production Cloud DevOps, Multi-Region GTM High Availability, SaaS Subscription Billing & Quota Metering, Enterprise Governance & Compliance, Developer Platform & Webhooks.
- **Phase 5.11 - 5.14**: Advanced Observability & Distributed Tracing (SRE), Capacity Planning & FinOps Cost Optimization, Zero-Trust Security & OWASP CRS WAF, Enterprise Deployment HA & Disaster Recovery.
- **Phase 5.15**: Final System Integration, Enterprise Performance Validation & Production Readiness (486 backend tests, 66 frontend tests, micro-benchmarks, 17 release gates).
- **Phase 6.1**: Cloud Infrastructure Architecture & Environment Provisioning (AWS EKS, Multi-AZ RDS & Redis, S3, Route 53, modular Terraform IaC).
- **Phase 6.2**: Cloud Deployment of Application Services (Production configs, container release tagging, Helm charts, automated rollback).
- **Phase 6.3**: Production Networking, DNS, TLS, API Gateway & Ingress (Dual ingress paths, AWS ALB controller, TLS 1.3, rate-limiting, custom domains).
- **Phase 6.4**: Production Database, Distributed State & Reliability (Multi-AZ RDS PostgreSQL 16, Redis 7 caching, connection pooling, automated DR).
- **Phase 6.5**: CI/CD Automation, GitOps & Zero-Downtime Deployment (GitHub Actions, ArgoCD GitOps, Trivy scans, zero-downtime canary rollouts).
- **Phase 6.6**: Production Monitoring, SRE Operations & Incident Response (Prometheus metrics, Grafana dashboards, SLO/SLI tracking, automated incident healing).
- **Phase 6.7**: Production Security Hardening, Secrets Management & Supply Chain Security (Zero-trust NetworkPolicies, Pod Security Restricted, AWS WAFv2 WebACL, TargetSecurityValidator SSRF protection, dual-key zero-downtime JWT rotation, External Secrets Operator IRSA, Cosign keyless signing, Kyverno admission control, 566 backend tests & 68 frontend tests passing).
- **Phase 6.8**: Live Traffic Migration, Canary Routing & Automated Rollback (Progressive canary Helm traffic splitting 5% -> 20% -> 50% -> 100%, Route 53 weighted & active-passive failover DNS, automated canary evaluation with 5xx delta & P99 latency gates, automated sub-second rollback, tenant custom domain DNS TXT/CNAME verification with SSRF prevention, CanaryDeployments UI, 577 backend tests & 74 frontend tests passing).
- **Phase 6.9**: Real-Time FinOps, Cloud Cost Telemetry & Tenant Unit Economics (AWS Cost Explorer telemetry ingestion, SimulatedCloudCostAdapter, least-privilege IRSA IAM policies, per-tenant unit economics and SaaS gross margin modeling, spend anomaly surge detection > 20%, approval-gated idle pruning with dry-run locks, FinOpsDashboard UI, 591 backend tests & 80 frontend tests passing).
- **Phase 6.10**: End-to-End Benchmarking, Chaos Validation & Final Production Launch Sign-Off (EndToEndProxyLoadBenchmarkTest live proxy load suite, 8-scenario SRE chaos game-day integration suite, verify-deployment.sh pre-launch gates, BENCHMARK_RESULTS.md, PRODUCTION_LAUNCH_SIGN_OFF.md, 597 backend tests & 80 frontend tests passing, 100% production sign-off).
- **Phase 7.1**: MLOps Pipeline, Model Drift Detection & Shadow A/B Routing (Model registry & telemetry evaluation, KS-statistic drift detection, dark shadow proxy routing, MlOpsDashboard UI, 610 backend tests, 86 frontend tests, 7 Python tests passing).
- **Phase 7.2**: Programmable L7 Edge Rules Engine, Custom Rate-Limit Buckets & Bot Fingerprinting (Tenant-scoped edge rules, path/header/IP matching, redirect/rewrite/custom-header actions, sliding-window rate limiting, bot client fingerprinting, EdgeRulesStudio UI, 628 backend tests, 90 frontend tests passing).
- **Phase 7.3**: WebSockets, gRPC / HTTP/2 Multiplexing & Server-Sent Events (SSE) Streaming Proxy (ProtocolUpgradeAndStreamRouter, sticky WebSocket backend pinning, zero-buffering chunked SSE streaming, gRPC trailers preservation, streaming connection tracking gauges, StreamingProtocols UI, 637 backend tests, 94 frontend tests passing).
- **Phase 7.4**: Enterprise IAM, SAML 2.0 / OIDC Single Sign-On & Granular Custom RBAC (Federated SAML 2.0 & OIDC corporate domain discovery, assertion replay attack protection cache, JIT user provisioning, SCIM 2.0 RFC 7643/7644 inbound automated provisioning with SHA-256 hashed Bearer tokens, 13 fine-grained PermissionScopes, TenantAccessValidator CustomRole checks, EnterpriseIam UI, 661 backend tests & 98 frontend tests passing).
- **Phase 7.5**: Developer Ecosystem, Official CLI (`smartlb-cli`), Declarative IaC Sync Engine & Interactive API Sandbox (Declarative `TenantConfiguration` manifest plan diff engine, atomic apply with SSRF shields and deployment audit logs, secret-free export, zero-dependency Python 3 `smartlb-cli` tool with HMAC-SHA256 request signing, Terraform custom provider reference schema, React Developer Sandbox UI, 670 backend tests, 103 frontend tests, 13 Python tests passing).
- **Stage 8**: Multi-Cluster Federation, Active-Active Global Mesh & CRDT Distributed State (Conflict-Free Replicated Data Types: `VectorClock`, `PNCounter`, `LwwElementSet` for distributed rate-limiting and split-brain resilience, cross-region HMAC-SHA256 authenticated gossip sync `/api/v1/federation/sync`, replay protection, automated regional evacuation with proportional traffic redistribution, multi-region Terraform module with Aurora Global DB & Route 53 latency routing, regional Helm values overlays, React Global Federation UI, 681 backend tests, 107 frontend tests, 13 Python tests passing).
- **Stage 9**: Real-Time Log Streaming, OpenTelemetry Collector & Distributed Trace Replay (Server-Sent Events real-time log streaming with zero-trust PII redaction and ring-buffer historical replay, OpenTelemetry OTLP export bridge with 10% baseline head sampling and 100% forced tail sampling on HTTP 5xx or latency spikes >= 500ms, 6-hop end-to-end request trace waterfall reconstruction, deterministic what-if trace replay against edge rules, hardened OTel Collector Helm deployment with restricted Pod Security, CloudWatch 90-day retention policies, TraceAndLogStudio UI, 692 backend tests, 110 frontend tests, 13 Python tests passing).
- **Stage 10**: Multi-Cloud Abstraction (GCP GKE / Azure AKS) & Hybrid On-Premises Edge Agent (MultiCloudProviderRegistry dynamic telemetry resolution across AWS, GCP, and Azure, GcpCloudCostAdapter and AzureCloudCostAdapter, TargetSecurityValidator and MultiCloudTargetHealthResolver strictly blocking Azure IMDS WireServer IP 168.63.129.16 and GCP metadata, lightweight zero-dependency Python 3 Hybrid Edge Agent with outbound-only HTTPS tunneling and local backend health probing, backend HybridEdgeAgentService with SHA-256 token hashing at rest and SECURITY audit events, multi-cloud Terraform modules for GCP and Azure, regional Helm values overlays, HybridMultiCloud UI, 708 backend tests, 113 frontend tests, 18 Python tests passing).
- **Stage 11**: Automated Compliance Engine (SOC 2 Type II, ISO 27001, PCI-DSS v4.0) & Policy-as-Code (13 continuous live control checks, SHA-256 cryptographic tamper-evident audit log hash chain verification, cryptographically signed JSON compliance evidence bundle export, pre-apply PolicyAsCodeEngine evaluating declarative IaC manifests, Open Policy Agent Rego policies for container security & strict PCI transit, Python CI/CD policy validator, React Compliance Center Studio UI, 721 backend tests, 117 frontend tests, 18 Python tests, 21-check verification script passing 100%).
- **Stage 12**: Autonomous Self-Healing Control Plane, AIOps Root-Cause Remediation & Final Enterprise Capstone (Cross-signal correlation across Backend Health, ML Drift, Distributed Tracing, and FinOps; 5 closed-loop remediation playbooks: UPSTREAM_POOL_DEGRADATION, ML_MODEL_DRIFT_SURGE, CANARY_ERROR_SPIKE, DDOS_BOT_FLOOD, REGIONAL_CLUSTER_DEGRADATION; autonomy modes: OBSERVE_ONLY, APPROVAL_REQUIRED, AUTONOMOUS_BOUNDED; 60s post-check verification with automated rollback safety; immutable audit logs with W3C trace correlation; React AIOps Command Center UI; 730 backend tests, 121 frontend tests, 18 Python tests, all 14 verification scripts passing 100%).

---

## Architecture & System Design

```
+--------------------------------------------------------------+
|                    React Management Dashboard                |
|           (Vite + React 19 + React Router + Axios)          |
+------------------------------+-------------------------------+
                               |
                               | HTTPS / JSON REST API
                               v
+--------------------------------------------------------------+
|                    Spring Boot Management Plane              |
|                                                              |
|  +------------------------+  +----------------------------+  |
|  | AuthController (JWT)   |  | TenantController           |  |
|  +------------------------+  +----------------------------+  |
|  | WebsiteController      |  | BackendServerController    |  |
|  +------------------------+  +----------------------------+  |
|  | RoutingPolicyController|  | DashboardController        |  |
|  +------------------------+  +----------------------------+  |
|                                                              |
|        TenantAccessValidator (Watertight Isolation)          |
+------------------------------+-------------------------------+
                               |
                               v
+--------------------------------------------------------------+
|                     PostgreSQL Database                      |
|                                                              |
|  [users] 1--N [tenant_memberships] N--1 [tenants]            |
|                                             |                |
|                                            1|                |
|                                             |                |
|                                             v                |
|                                        [websites]            |
|                                         |      |             |
|                                        1|     1|             |
|                                         |      |             |
|                                         v      v             |
|                        [backend_servers]      [routing_policies]
+--------------------------------------------------------------+
```

---

## Domain Model & Multi-Tenant Isolation

1. **`User`**: Global user account. Registration assigns strictly `Role.CUSTOMER`.
2. **`Tenant`**: Customer organization boundary (`id`, `name`, `slug`, `status`).
3. **`TenantMembership`**: Explicit row-level isolation binding users to tenants with roles (`OWNER`, `ADMIN`, `MEMBER`, `VIEWER`).
4. **`Website`**: Application/domain managed under a tenant (`id`, `tenant_id`, `name`, `domain`, `description`, `status`). Enforces unique domain across the platform.
5. **`BackendServer`**: Upstream backend node (`id`, `website_id`, `name`, `host`, `port`, `weight`, `enabled`). Validates IP/hostname format and port 1–65535, weight 1–100 without outbound SSRF requests. Unique constraint on `(website_id, host, port)`.
6. **`RoutingPolicy`**: Load balancer strategy configuration (`ROUND_ROBIN`, `LEAST_CONNECTIONS`, `WEIGHTED_ROUND_ROBIN`, `enabled`). Default policy created automatically when a website is registered.
7. **Tenant Isolation Chain**:
   - Every request verifies: Authenticated User -> Tenant Membership -> Website ownership -> Server/Policy ownership.
   - Cross-tenant resource hijacking is impossible via URL manipulation.

---

## REST API Reference

All `/api/v1/tenants/**` endpoints require `Authorization: Bearer <token>`.

### Authentication & Health
- `POST /api/v1/auth/register` — Register a customer account
- `POST /api/v1/auth/login` — Login and receive JWT access token
- `GET /api/v1/health` — Public health check

### Tenant Management
- `POST /api/v1/tenants` — Create a new tenant (creator becomes OWNER)
- `GET /api/v1/tenants/me` — List all tenants accessible to the caller
- `GET /api/v1/tenants/{tenantId}` — Get tenant details
- `PUT /api/v1/tenants/{tenantId}` — Update tenant name (OWNER or ADMIN)
- `GET /api/v1/tenants` — List all tenants (ADMIN only)

### Dashboard Configuration Metrics
- `GET /api/v1/tenants/{tenantId}/dashboard/summary` — Returns real configuration counts:
  ```json
  {
    "totalWebsites": 3,
    "totalServers": 8,
    "enabledServers": 7,
    "totalPolicies": 3
  }
  ```

### Website Management
- `POST /api/v1/tenants/{tenantId}/websites` — Register a website
- `GET /api/v1/tenants/{tenantId}/websites?page=0&size=10` — Paginated list of tenant websites
- `GET /api/v1/tenants/{tenantId}/websites/{websiteId}` — Get website details
- `PUT /api/v1/tenants/{tenantId}/websites/{websiteId}` — Update name, description, status (`ACTIVE`/`INACTIVE`)
- `DELETE /api/v1/tenants/{tenantId}/websites/{websiteId}` — Cascade delete website, its servers, and policy

### Backend Server Management
- `POST /api/v1/tenants/{tenantId}/websites/{websiteId}/servers` — Register a backend server
- `GET /api/v1/tenants/{tenantId}/websites/{websiteId}/servers?page=0&size=10` — Paginated list of servers
- `GET /api/v1/tenants/{tenantId}/websites/{websiteId}/servers/{serverId}` — Get server details
- `PUT /api/v1/tenants/{tenantId}/websites/{websiteId}/servers/{serverId}` — Update server (name, host, port, weight, enabled)
- `PATCH /api/v1/tenants/{tenantId}/websites/{websiteId}/servers/{serverId}/status` — Enable/disable server administratively
- `DELETE /api/v1/tenants/{tenantId}/websites/{websiteId}/servers/{serverId}` — Delete server

### Routing Policy Management
- `GET /api/v1/tenants/{tenantId}/websites/{websiteId}/routing-policy` — Get website's routing policy
- `PUT /api/v1/tenants/{tenantId}/websites/{websiteId}/routing-policy` — Configure strategy (`ROUND_ROBIN`, `LEAST_CONNECTIONS`, `WEIGHTED_ROUND_ROBIN`) and enabled state
- `PATCH /api/v1/tenants/{tenantId}/websites/{websiteId}/routing-policy/status` — Toggle policy enabled state

---

## React Management Dashboard (`frontend/`)

Built with Vite, React 19, React Router, and Axios:
- **Navigation & Layout**: Persistent Sidebar and Top Header with live Tenant switcher and "+ New Tenant" trigger.
- **Login & Registration**: Auth token stored in `sessionStorage` with Axios request interceptors and automatic 401 redirection.
- **Dashboard Overview**: Summary cards showing actual database configuration counts, quick action links, and recent applications.
- **Website Management**: Full CRUD interface with domain format validation, status badges, and cascading delete warnings.
- **Backend Server Management**: Target application selector, server grid, live enable/disable toggle switch with instant `PATCH` calls.
- **Routing Policies**: Interactive cards for Round Robin, Least Connections, and Weighted Round Robin with save controls and operational status toggle.

---

## Quick Start & Running Locally

### 1. Backend

Set the environment variables:
```bash
export DB_USERNAME="your_postgres_username"
export DB_PASSWORD="your_postgres_password"
export JWT_SECRET="$(openssl rand -base64 32)"
```

## Domain Ownership Verification
Registering a website no longer lets a tenant route traffic for a domain they do not control (e.g. `google.com`):
- A new website on a public domain starts **unverified** and receives a DNS challenge token. The reverse proxy returns 404 for its `Host` until the tenant publishes `_smartlb-challenge.<domain> TXT "<token>"` and calls `POST /api/v1/tenants/{tenantId}/websites/{websiteId}/verify-domain` (or uses **Unverified → Check DNS & Verify** in the dashboard).
- Reserved names that nobody can own publicly (`*.local`, `*.test`, `*.localhost`, `*.example`, `*.invalid`, `example.com/net/org`) are verified immediately, so local development works without DNS.
- Custom domains (`/domains/{id}/verify`, `/domains/{id}/verify-dns`) now perform the same real DNS TXT lookup; the former client-controlled `simulated*` query parameters were removed.
- Config: `smartlb.domain-verification.enabled` (`SMARTLB_DOMAIN_VERIFICATION_ENABLED`, default `true`), `smartlb.domain-verification.exempt-suffixes`, `smartlb.domain-verification.dns-timeout-ms`.
- Migration `V4__website_domain_ownership_verification.sql` grandfathers existing websites as verified.

## Phase 3: Core Load Balancing Engine & Reverse Proxy
- **HTTP Reverse Proxy Endpoint**: `ANY /proxy/**`
  - Strips `/proxy` prefix and forwards transparently to active upstream backend.
  - Resolves target website via `X-SmartLB-Domain` or `Host` header (ignoring port).
  - Preserves HTTP methods (GET, POST, PUT, PATCH, DELETE, HEAD, OPTIONS), query parameters, request bodies, and upstream response headers.
  - Filters hop-by-hop headers and adds standard `X-Forwarded-*` headers.
- **Routing Strategies**:
  - `ROUND_ROBIN`: Uniform thread-safe cycling across eligible servers per website.
  - `WEIGHTED_ROUND_ROBIN`: Proportional distribution respecting configured weights (1–100).
  - `LEAST_CONNECTIONS`: In-flight active request tracking with round-robin tie-breaking.
- **Active Backend Health Monitoring**:
  - Periodic background health probes (`/health`) with configurable intervals, connect/response timeouts, failure thresholds (default: 3), and recovery thresholds (default: 2).
  - Transitions servers across `UNKNOWN`, `HEALTHY`, and `UNHEALTHY` states.
  - Automatic exclusion of disabled, unhealthy, or unknown backends from routing.
  - Strict SSRF protection rejecting cloud metadata IP addresses (`169.254.169.254`, etc.) and redirect hijacking.

---

## Running the Application Locally

### 1. Backend (Spring Boot 4.0.8 / Java 21)

Set environment variables in `.env` or pass via CLI.

Run test suite:
```bash
./mvnw clean test
```

## Phase 4: Real-Time Telemetry, Observability & Monitoring Dashboard
- **Request Telemetry**:
  - Transparently instruments reverse proxy forwardings using monotonic nanosecond timers.
  - Tracks tenant ID, website ID, backend ID, status codes, latencies, timeouts, and connection errors without logging sensitive headers, JWTs, or credentials.
  - Thread-safe in-memory sliding window accumulators (`WindowMetricsAccumulator`) calculate real-time throughput, average latency, and P50/P95/P99 latency percentiles.
- **Historical PostgreSQL Telemetry**:
  - Periodically flushes aggregated 10-second metric windows into `telemetry_aggregates` table.
  - Automatically records health state changes in `health_transition_events` audit table.
  - Automatic scheduled daily retention purge (`smartlb.telemetry.retention-days`).
- **Monitoring REST APIs**:
  - `GET /api/v1/tenants/{tenantId}/monitoring/overview`: Aggregated KPIs (requests, success rate, throughput, avg/p50/p95/p99 latency, backend health breakdown, JVM memory/uptime).
  - `GET /api/v1/tenants/{tenantId}/monitoring/timeseries`: Time-bucketed throughput and latency trend data.
  - `GET /api/v1/tenants/{tenantId}/monitoring/websites/{websiteId}/servers`: Per-backend active in-flight requests, total traffic, error rates, and probe timestamps.
  - `GET /api/v1/tenants/{tenantId}/monitoring/health-events`: Audit log of backend operational health transitions.
- **React Monitoring Dashboard**:
  - Dedicated `/monitoring` page with real-time KPI cards, time range filter (5m, 15m, 1h, 6h, 24h), historical trend table, and health audit table with bounded 15s auto-polling.

---

## Running the Application Locally

### 1. Backend (Spring Boot 4.0.8 / Java 21)

Set environment variables in `.env` or pass via CLI.

Run test suite:
```bash
./mvnw clean test
```

Start Spring Boot application (port 8080):
```bash
./mvnw spring-boot:run
```

### 2. Frontend

Navigate to `frontend/`:
```bash
cd frontend
npm install
npm test
npm run dev
```
Open `http://localhost:5173` in your browser.

---

## Test Suite Verification & Production Readiness

- **Backend Test Suite**: **637 tests passing (0 failures, 0 errors, 0 skipped)**
  - Unit, Controller, Service, and Repository integration tests across all modules.
  - End-to-End Customer Lifecycle Integration (`CustomerJourneyEndToEndIntegrationTest`)
  - Cloud Deployment Verification (`CloudDeploymentVerificationIntegrationTest`)
  - Multi-Tenant Security & Isolation Validation (`MultiTenantSecurityIsolationIntegrationTest`)
  - Concurrency & Atomic Operations (`ConcurrentOperationsIntegrationTest`)
  - Resilience, Circuit Breakers & Fallback Modes (`SystemResilienceAndFailureIntegrationTest`)
  - Micro-Benchmark Load Strategy Comparison (`LoadBalancerAlgorithmBenchmarkTest`)
  - Full-Pipeline Proxy Load & Failover Benchmark (`EndToEndProxyLoadBenchmarkTest`)
  - SRE Chaos Game Day Integration Drills (`SreGameDayEndToEndChaosTest`)
  - MLOps Shadow A/B Evaluation & Auto-Promotion Suite (`ModelEvaluationServiceTest`)
  - Programmable L7 Edge Rules Engine, Custom Token-Bucket Rate Limiter & Bot Fingerprinting Suite (`EdgeRuleServiceTest`, `TokenBucketRateLimiterServiceTest`, `BotFingerprintAnalyzerTest`, `EdgeRulesControllerTest`)
  - WebSockets RFC 6455, Server-Sent Events (SSE) & gRPC / HTTP/2 Streaming Suite (`ProtocolUpgradeAndStreamRouterTest`, `StreamingProtocolControllerTest`)
- **Frontend Test Suite**: **94 tests passing across 22 test suites (100% pass rate)**
  - Vitest + React Testing Library verifying all tenant pages, modal workflows, auth contexts, RBAC filters, billing, capacity planning, governance, observability, developer portal, FinOps dashboard, MLOps shadow routing dashboard, L7 Edge Rules & Bot Defense Studio, and WebSockets & Streaming Gateway.
- **Production Performance Validation**:
  - `ROUND_ROBIN`: 3,089,280.2 req/s (P99: 0.21 µs)
  - `LEAST_CONNECTIONS`: 1,143,390.8 req/s (P99: 1.25 µs)
  - `WEIGHTED_ROUND_ROBIN`: 166,783.0 req/s (P99: 10.46 µs)
  - `INTELLIGENT`: 6,551.5 req/s (P99: 241.17 µs)
- **AI/ML Workload Prediction**:
  - `HistGradientBoosting` model achieving $R^2 = 0.8214$ on holdout test datasets, significantly outperforming moving average and naive baselines.
- **Production Readiness**:
  - Evaluated against 17 enterprise release criteria: **17 / 17 Gates Passed**.
  - Detailed report: [docs/FINAL_SYSTEM_INTEGRATION_AND_PRODUCTION_READINESS.md](docs/FINAL_SYSTEM_INTEGRATION_AND_PRODUCTION_READINESS.md).


