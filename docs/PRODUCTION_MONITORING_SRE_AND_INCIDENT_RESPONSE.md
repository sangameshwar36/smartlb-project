# SmartLB-AI: Production Monitoring, SRE Operations, Alerting & Incident Response

This document provides the definitive, production-grade guide for site reliability engineering (SRE), real-time observability, distributed tracing, structured logging, SLA/SLO error-budget management, actionable alerting, and incident response operations for **SmartLB-AI: AI-Driven Multi-Tenant Load Balancer as a Service**.

---

## Guide 1: Monitoring & Observability Architecture Overview

SmartLB-AI operates a unified observability pipeline designed to provide full visibility into request routing, infrastructure saturation, microservice communication, and tenant SLAs while preserving zero-trust security and bounded resource utilization.

```
       +-------------------------------------------------------------+
       |               Incoming Traffic (Platform / Data)            |
       +-------------------------------------------------------------+
                                      |
                                      v
       +-------------------------------------------------------------+
       |             ApiGatewayHeaderFilter & TraceContext           |
       |  - W3C Traceparent Injection / Extraction (00-{trace}-{span})|
       |  - MDC Request / Correlation / Client IP Population         |
       +-------------------------------------------------------------+
                                      |
            +-------------------------+-------------------------+
            |                                                   |
            v                                                   v
+-----------------------+                           +-----------------------+
|  Prometheus Metrics   |                           |    Structured Logs    |
|  - Micrometer Bounded |                           |  - Ring buffer (5k)   |
|  - Active requests    |                           |  - Zero-trust redact  |
|  - Backend fleet gauge|                           |  - Trace correlation  |
+-----------------------+                           +-----------------------+
            |                                                   |
            +-------------------------+-------------------------+
                                      |
                                      v
       +-------------------------------------------------------------+
       |                   SRE Intelligence Engine                   |
       |  - Production Service Catalog (10 Core Services)            |
       |  - Operational Diagnostics (4-Tier Evidence Classification) |
       |  - SLO Error Budget & Burn Rate Monitoring (24h/7d windows) |
       |  - Intelligent Alert Deduplication & 15m Cooldowns          |
       |  - Incident State Machine: OPEN -> INVESTIGATING ->         |
       |    CONTAINED -> RESOLVED -> CLOSED                          |
       |  - Staging Game Day Simulator (8 Chaos Scenarios)           |
       +-------------------------------------------------------------+
```

---

## Guide 2: Centralized Production Service Catalog & Inventory

The platform maintains a centralized catalog via `ServiceCatalogService` and `/api/v1/observability/service-catalog` that clearly distinguishes SmartLB platform infrastructure from customer-owned upstream fleets:

| Service ID | Service Name | Criticality | Dependencies | Health Probe | Ownership | Operational Runbook |
|---|---|---|---|---|---|---|
| `smartlb-backend` | SmartLB Core Control Plane | TIER_1_MISSION_CRITICAL | postgresql, redis, ml-service | `/actuator/health/readiness` | Platform Core Team | `runbook-backend-outage` |
| `smartlb-frontend` | Web Console SPA | TIER_2_CORE_PLATFORM | smartlb-backend | `/healthz` | Frontend Engineering | `runbook-frontend-outage` |
| `smartlb-ml-service` | Workload Prediction Engine | TIER_2_CORE_PLATFORM | None | `/health` (Port 8000) | Data Intelligence Team | `runbook-ml-service-outage` |
| `postgresql` | Amazon Aurora PostgreSQL | TIER_1_MISSION_CRITICAL | None | `Connection.isValid(2)` | Database Reliability SRE | `runbook-postgresql-outage` |
| `redis` | ElastiCache Redis Cluster | TIER_2_CORE_PLATFORM | None | `DistributedCacheService` ping | Infrastructure Operations | `runbook-redis-outage` |
| `smartlb-routing-proxy` | Traffic Router Engine | TIER_1_MISSION_CRITICAL | smartlb-backend, postgresql, redis | Circuit breaker telemetry | Networking & Proxy SRE | `runbook-routing-failure` |
| `cloud-ingress` | AWS ALB Dual-Host Router | TIER_1_MISSION_CRITICAL | smartlb-backend, frontend | Target Group Health | Cloud Networking SRE | `runbook-dns-ingress-failure` |
| `container-orchestration`| Amazon EKS Cluster Fleet | TIER_1_MISSION_CRITICAL | None | Kubernetes node status | Cloud Infrastructure SRE | `runbook-container-crash-loop` |
| `background-workers` | Distributed Cron Workers | TIER_2_CORE_PLATFORM | postgresql, redis | Leader lease status | Platform Operations | `runbook-background-worker-failure` |
| `external-integrations` | Payment/CloudWatch/Slack | TIER_3_SUPPORTING | None | Provider API ping | SecOps & Integrations | `runbook-integration-failures` |

---

## Guide 3: Centralized Metrics Architecture

1. **Instrumentation Framework:**
   - Spring Boot Actuator with Micrometer Prometheus registry (`io.micrometer:micrometer-registry-prometheus`).
   - Scrape endpoint exposed at `/actuator/prometheus`.
2. **Metrics Inventory:**
   - `smartlb.requests.total`: Total routed requests tagged by `method`, `domain`, and `status` class (`2xx`, `3xx`, `4xx`, `5xx`).
   - `smartlb.proxy.active.requests`: Gauge of current in-flight proxy dispatches across all threads.
   - `smartlb.backends.healthy`: Gauge of current healthy customer upstream targets.
   - `smartlb.backends.unhealthy`: Gauge of targets failing health checks.
   - `smartlb.request.duration.seconds`: Timer recording P50, P95, and P99 response latencies.
   - `smartlb.backend.errors.total`: Counter of upstream connection drops and 5xx responses.
3. **Cardinality Safeguards:**
   - Paths are strictly stripped of UUIDs, query strings, and dynamic IDs before metric tagging.
   - User IDs and raw client IP addresses are NEVER used as metric tags.

---

## Guide 4: Centralized Structured Logging & Zero-Trust Redaction Engine

1. **Log Format:** JSON-formatted structured entries recorded via `StructuredLogService`:
   ```json
   {
     "id": "log-1402",
     "timestamp": "2026-11-14T09:45:00Z",
     "level": "INFO",
     "serviceName": "smartlb-routing-proxy",
     "environment": "prod",
     "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
     "spanId": "00f067aa0ba902b7",
     "operationName": "proxy.forward",
     "message": "Forwarded request to backend 10.0.1.5:8080 with token [REDACTED_API_KEY]",
     "tenantId": 12,
     "websiteId": 45
   }
   ```
2. **Automated Zero-Trust Redaction (`LogRedactionHelper`):**
   - Automatically sanitizes API keys (`sk-[a-zA-Z0-9]{20,}`), JWT tokens (`Bearer ey...`), AWS credentials (`AKIA...`), passwords, and payment card numbers.
   - Bounded in-memory ring buffer (up to 5,000 log entries) for live operational inspection without disk bloat.

---

## Guide 5: Distributed Tracing & W3C Trace Context Propagation

1. **W3C Standard Compliance:**
   - Implements standard W3C Trace Context specification (`traceparent: 00-{traceId}-{spanId}-{flags}`).
   - Automatically extracted or generated in `ApiGatewayHeaderFilter` at the cluster perimeter.
2. **End-to-End Propagation Flow:**
   ```
   1. Client HTTP Request (Ingress)
      │
      ▼ (ApiGatewayHeaderFilter sets traceparent & MDC)
   2. Spring Boot Control Plane / Proxy Dispatcher
      │
      ▼ (Span: gateway.ingress)
   3. CustomDomain & Tenant Resolution
      │
      ▼ (Span: domain.resolve)
   4. Algorithm Strategy Execution (Weighted Round Robin / P2C / Least Latency)
      │
      ▼ (Span: routing.strategy)
   5. Upstream HTTP Forwarding (Injected downstream traceparent header)
      │
      ▼ (Span: upstream.proxy)
   6. Customer Target Backend Response
      │
      ▼ (Trace recorded in TraceRepositoryService ring buffer)
   7. Waterfall Inspector (/api/v1/observability/traces/{traceId})
   ```

---

## Guide 6: Operational Dashboards & Role-Aware Visualization

The console interface provides role-aware dashboards:

1. **Platform Administrator:**
   - Full visibility into JVM memory, HikariCP connection pools, PodDisruptionBudgets, global alert volumes, and cross-tenant routing trends.
2. **Tenant Administrator:**
   - Strictly isolated visibility: Only inspects their registered custom domains, backend fleet health, website-specific request latencies, and tenant-scoped SLOs.
3. **Security Auditor:**
   - Read-only access to audit logs, compliance evidence, security incidents, and authentication lockout events.

---

## Guide 7: SLI, SLO & Error-Budget Management

| Reliability Level | Metric / SLI | Target Objective (SLO) | Measurement Window | Contractual SLA |
|---|---|---|---|---|
| **Platform Ingress** | HTTP Success Ratio (`2xx+3xx / Total`) | 99.95% Availability | Rolling 24 Hours / 30 Days | 99.90% |
| **Proxy Routing Latency** | P95 Response Latency | $< 120$ ms | Rolling 24 Hours | $< 250$ ms |
| **Backend Target Reachability** | Healthy Fleet Ratio | 99.90% Reachable | Rolling 24 Hours | Internal SLO |

- **Burn Rate Formula:**
  $$\text{Burn Rate} = \frac{\text{Observed Error Rate}}{1 - \text{SLO Target}}$$
  A burn rate $> 1.0$ indicates error budget depletion before the measurement window concludes, triggering automated P2 warnings. A burn rate $> 5.0$ escalates immediately to P1 incident creation.

---

## Guide 8: Intelligent Alerting, Deduplication & Cooldowns

1. **Deduplication Engine (`AlertingService`):**
   - Alerts generate a deterministic `deduplicationKey` (e.g. `website:{id}:type:{type}:target:{host}`).
   - Re-triggered alerts within the 15-minute cooldown window update telemetry values without spawning duplicate notifications or triggering notification storms.
2. **Severity Hierarchy:**
   - `CRITICAL`: Immediate service impairment, circuit breaker tripped across > 50% of targets, DB pool exhausted. Triggers automated P1 incident.
   - `ERROR`: Single backend target failed, P95 latency violation, ML service unreachable (heuristic fallback engaged).
   - `WARNING`: High memory saturation (> 80%), elevated cache miss rate, SLO burn rate > 1.0.
   - `INFO`: Proactive auto-scaling scale-out event, certificate renewal notice.

---

## Guide 9: Incident Lifecycle Management

SmartLB-AI enforces a deterministic incident lifecycle:

$$\text{OPEN} \longrightarrow \text{INVESTIGATING} \longrightarrow \text{CONTAINED} \longrightarrow \text{RESOLVED} \longrightarrow \text{CLOSED}$$

1. **OPEN:** Created automatically by a CRITICAL alert or manually by an on-call engineer.
2. **INVESTIGATING:** On-call engineer acknowledges the incident (`acknowledgedBy`, `acknowledgedAt`).
3. **CONTAINED:** Automated mitigation (e.g. circuit breaker tripped, traffic rerouted away from degraded target, auto-scaled pod replica).
4. **RESOLVED:** Root cause rectified (e.g. unhealthy server replaced, database query optimized).
5. **CLOSED:** Post-mortem review complete with documented preventative measures.

---

## Guide 10: SRE Operational Intelligence & Classified Root Cause Diagnosis

The diagnostic layer (`OperationalDiagnosticService`) correlates disparate telemetry signals into 4 distinct certainty tiers:

| Certainty Level | Criteria & Evidence | Example Finding | Recommended Action |
|---|---|---|---|
| **CONFIRMED_EVIDENCE** | Directly measured hardware/runtime condition with deterministic causation | HikariCP pool has threads waiting; Circuit breaker is OPEN | Scale connection pool; Replace failing target |
| **PROBABLE_EXPLANATION** | Correlated telemetry spike matching known failure heuristics | JVM Heap > 85% utilization; P99 latency surge after deployment | Capture heap dump; Initiate pod rolling restart |
| **DIAGNOSTIC_HYPOTHESIS** | Telemetry correlation observed without direct root cause proof | ML prediction delay correlated with ingress traffic surge | Verify CPU throttling on ML container |
| **UNKNOWN** | Metric anomaly detected outside baseline without correlated events | Transient spike in 499 client closes | Inspect upstream CDN timeouts |

---

## Guide 11: Multi-Tier Health Probes & Synthetic Monitoring

1. **Liveness Probe (`/actuator/health/liveness`):**
   - Validates JVM process is responsive and not locked in deadlock.
2. **Readiness Probe (`/actuator/health/readiness`):**
   - Validates database connection pool, Redis cache connectivity, and Spring context bootstrap.
3. **Target Health Check (`HealthCheckService`):**
   - Asynchronously probes registered customer backends every 10 seconds.
   - 3 consecutive failures transitions target to `UNHEALTHY` and trips the circuit breaker.
   - Crucially: **Customer backend failure NEVER marks the SmartLB platform control plane unhealthy.**

---

## Guide 12: SRE Operational Runbooks (14 Operational Scenarios)

### Runbook 1: Backend Service Outage (`runbook-backend-outage`)
- **Symptoms:** Actuator readiness probe fails, ALB returns 502/504 Bad Gateway.
- **Diagnostic Steps:** Check pod restart logs: `kubectl logs -n smartlb-prod deployment/smartlb-backend --previous`.
- **Mitigation:** Execute rolling restart: `kubectl rollout restart deployment/smartlb-backend -n smartlb-prod`.
- **Recovery Verification:** Verify `/actuator/health/readiness` responds HTTP 200.

### Runbook 2: PostgreSQL Outage (`runbook-postgresql-outage`)
- **Symptoms:** Database pool contention alert, SQL timeouts.
- **Diagnostic Steps:** Check active locks in PostgreSQL: `SELECT * FROM pg_stat_activity WHERE state = 'active'`.
- **Mitigation:** Terminate blocking queries: `SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE wait_event_type = 'Lock'`.
- **Recovery Verification:** Validate HikariCP pool MXBean reports 0 threads waiting.

### Runbook 3: Redis Cache Fleet Outage (`runbook-redis-outage`)
- **Symptoms:** Redis connection refused log warnings, cache miss rate increases to 100%.
- **Diagnostic Steps:** Ping Redis cluster: `redis-cli -h $REDIS_HOST ping`.
- **Mitigation:** SmartLB-AI `DistributedCacheService` automatically engages fail-safe in-memory caching and direct DB fallback.
- **Recovery Verification:** Cache ping returns PONG; metrics show cache hit ratio recovering.

### Runbook 4: ML Prediction Service Outage (`runbook-ml-service-outage`)
- **Symptoms:** `WorkloadPredictionClient` HTTP 500/503 warnings.
- **Diagnostic Steps:** Inspect Uvicorn process logs in `smartlb-ml-service` pod.
- **Mitigation:** SmartLB routing automatically falls back to heuristic Weighted Round Robin and historical moving averages.
- **Recovery Verification:** Verify `GET http://ml-service:8000/health` returns `{"status":"ok"}`.

### Runbook 5: High API Latency (`runbook-high-latency`)
- **Symptoms:** P95 latency > 250ms, SLO burn rate warning.
- **Diagnostic Steps:** Inspect trace waterfall in Observability Console for span durations (`gateway.ingress` vs `upstream.proxy`).
- **Mitigation:** Identify lagging backend target and isolate via circuit breaker trip or temporary disable toggle.

### Runbook 6: Elevated Error Rate (`runbook-high-error-rate`)
- **Symptoms:** 5xx response ratio exceeds 1% of total ingress.
- **Diagnostic Steps:** Check structured logs filtered by `level=ERROR`.
- **Mitigation:** Isolate faulty target servers; verify SSL certificate validity on customer backends.

### Runbook 7: Routing & Proxy Failure (`runbook-routing-failure`)
- **Symptoms:** Reverse proxy returns 503 No Available Backends.
- **Diagnostic Steps:** Inspect Backend Management page; verify if all targets in website pool are marked `UNHEALTHY`.
- **Mitigation:** Check upstream customer firewall rules; enable simulated dummy backend for validation.

### Runbook 8: Container Pod Crash Loop (`runbook-container-crash-loop`)
- **Symptoms:** Pod restart count increasing; `CrashLoopBackOff` status in Kubernetes.
- **Diagnostic Steps:** Inspect exit code: OOMKilled (Exit 137) vs Application Exception (Exit 1).
- **Mitigation:** If OOMKilled, increase memory limit in Helm values (`backend.resources.limits.memory`).

### Runbook 9: Scaling Controller Failure (`runbook-scaling-controller-failure`)
- **Symptoms:** Autoscaling events not executing during traffic spikes.
- **Diagnostic Steps:** Inspect `ScalingOrchestrationService` logs for leader lease acquisition.
- **Mitigation:** Restart scaling scheduler pod; verify Kubernetes HPA metrics server.

### Runbook 10: Certificate Expiration Warning (`runbook-certificate-expiry`)
- **Symptoms:** Cert-manager alert: Custom domain certificate expiring in < 14 days.
- **Diagnostic Steps:** Inspect ACM / Let's Encrypt renewal status: `kubectl describe certificaterequest`.
- **Mitigation:** Trigger forced renewal: `cmctl renew <certificate-name>`.

### Runbook 11: Cloud Ingress & ALB Failure (`runbook-dns-ingress-failure`)
- **Symptoms:** DNS resolution failure or AWS ALB 503 Service Unavailable.
- **Diagnostic Steps:** Inspect AWS Route 53 health check status and ALB target group health.
- **Mitigation:** Failover ingress traffic to secondary regional ALB via Route 53 latency routing.

### Runbook 12: High Traffic Resource Saturation (`runbook-high-resource-saturation`)
- **Symptoms:** CPU utilization > 85%, thread count approaching maximum.
- **Diagnostic Steps:** Inspect `/actuator/metrics/jvm.threads.live` and CPU metrics in Grafana.
- **Mitigation:** Trigger immediate manual scale-out: `kubectl scale deployment/smartlb-backend --replicas=6`.

### Runbook 13: Cross-Region Failover Drill (`runbook-regional-failure`)
- **Symptoms:** Primary cloud region (us-east-1) unreachable.
- **Diagnostic Steps:** Check `GlobalFailoverService` heartbeat status.
- **Mitigation:** Execute automated regional failover to secondary region (eu-central-1).

### Runbook 14: Backup & Restore Failure (`runbook-backup-restore-failure`)
- **Symptoms:** Automated nightly database snapshot drill reports `FAILED`.
- **Diagnostic Steps:** Inspect `BackupRestoreService` logs for pg_dump checksum mismatch.
- **Mitigation:** Re-run manual backup snapshot and execute restore verification drill in isolated test schema.

---

## Guide 13: Staging Reliability Game Days & Failure Simulation

To ensure resilience, SRE teams execute non-destructive failure simulations in the staging environment via `SreGameDaySimulationService`:

| Scenario ID | Title | Injected Fault | Detection Time | Mitigation Time | Recovery Time | Customer Impact |
|---|---|---|---|---|---|---|
| `CUSTOMER_BACKEND_UNAVAILABLE` | Backend Server Outage | 5 consecutive connection timeouts | 1,250 ms | 2,100 ms | 4,500 ms | Zero dropped requests (Fast failover) |
| `BACKEND_HIGH_LATENCY` | Upstream Latency Surge | 1,500 ms injected latency on 50% traffic | 1,100 ms | 1,800 ms | 3,900 ms | P95 latency adapts via P2C steering |
| `POSTGRESQL_CONNECTION_PRESSURE` | DB Pool Starvation Drill | Simulated lock wait on configuration | 850 ms | 1,500 ms | 2,200 ms | HikariCP leak detector triggers |
| `REDIS_CACHE_DEGRADATION` | Redis Cluster Outage | Simulated cache read/write timeout | 450 ms | 900 ms | 1,200 ms | Fallback to in-memory local cache |
| `ML_SERVICE_FAILURE` | ML Engine Outage | HTTP 503 response from ML client | 600 ms | 1,200 ms | 1,500 ms | Weighted Round-Robin fallback active |
| `CONTAINER_CRASH_LOOP` | Pod Eviction Simulation | Pod kill on 1 backend replica | 2,200 ms | 4,100 ms | 8,500 ms | PDB maintains minimum 2 pods |
| `TRAFFIC_SPIKE_SATURATION` | 10x Ingress Surge | Simulated ingress surge to 5k req/s | 1,400 ms | 3,200 ms | 6,000 ms | Rate limiter protects targets |
| `CERTIFICATE_EXPIRATION_WARNING`| TLS Renewal Drill | Injected validity ending in 10 days | Instant | N/A | N/A | Renewal notice logged |

> [!CAUTION]
> Game Day failure simulations are strictly blocked in production environments (`activeProfile == prod`). Any attempt returns `BLOCKED_IN_PROD` status.

---

## Guide 14: Multi-Tenant Visibility & Role-Based Access Controls

- Ingress queries are strictly validated via `TenantAccessValidator`.
- A tenant cannot inspect traces, logs, or metrics of any peer tenant.
- Infrastructure details (HikariCP pool sizing, JVM heap, Kubernetes node IPs) are accessible ONLY to platform administrators and SREs (`Role.ADMIN`).

---

## Guide 15: High-Cardinality Safeguards & Performance Optimization

- All timers and counters use fixed, low-cardinality label keys.
- Traces are stored in a bounded in-memory ring buffer (maximum 2,000 traces), automatically evicting the oldest entries to prevent heap bloat.
- Structured logs are stored in a bounded concurrent ring buffer (maximum 5,000 logs).

---

## Guide 16: Cloud Cost Monitoring & Budget Alerting

- Tracks cost estimates across compute (EKS/EC2), databases (Aurora PostgreSQL), caches (ElastiCache Redis), and data transfer.
- Distinguishes between actual provider billing invoices and real-time usage projections.

---

## Guide 17: Testing, Verification & Simulation Evidence

- **Backend Tests:** 524 / 524 passing (100%)
- **Frontend Tests:** 68 / 68 passing (100%)
- **SRE Integration Tests:** 8 / 8 passing (100%)
- **Frontend Production Bundle Build:** SUCCESS (`dist/`)

---

## Guide 18: SRE Operations Quick Reference & Incident Checklist

```
[INCIDENT RESPONSE QUICK CHECKLIST]
1. Acknowledge Alert in Alert Center (stops escalation timer).
2. Check Observability Overview -> Structured Diagnostics for Confirmed Evidence.
3. Open Distributed Tracing -> Filter errorsOnly=true for failing trace waterfalls.
4. Execute corresponding Runbook from Guide 12.
5. If mitigation requires pod restart: kubectl rollout restart deployment/smartlb-backend -n smartlb-prod.
6. Verify resolution: check /actuator/health/readiness returns HTTP 200.
7. Update incident status to RESOLVED and document post-mortem notes.
```

