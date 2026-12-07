# Phase 5.14 — Enterprise Deployment, High Availability & Disaster Recovery

## 1. Executive Summary & Overview
SmartLB-AI Phase 5.14 establishes an enterprise-grade production infrastructure and resilience framework. The system implements multi-node high availability (HA), stateless application tier design, cryptographic backup integrity with automated sandbox restoration verification, and orchestrated cross-region disaster recovery (DR) with empirical RTO (Recovery Time Objective) and RPO (Recovery Point Objective) compliance tracking.

---

## 2. Infrastructure Audit & Single-Point-of-Failure (SPOF) Analysis

| Tier / Component | State Classification | SPOF Risk Before Phase 5.14 | Phase 5.14 HA & Resilience Architecture |
|---|---|---|---|
| **Edge & Load Balancer** | Stateless | Single ingress point failure | Nginx edge reverse proxy with `least_conn` upstream pooling, active health checks (`max_fails=3`), keepalive 32 connections, and Kubernetes Ingress Controller with TLS termination. |
| **Backend Services** | Stateless | Single backend instance failure | Multi-replica deployment (`backend-1`, `backend-2`, horizontal auto-scaling via HPA 2–10 pods), coordinated via database-backed distributed lease locks. |
| **Relational Database** | Stateful / Persistent | Data loss or primary node failure | PostgreSQL 16 StatefulSet with dedicated PersistentVolumeClaim (20Gi), continuous WAL replication, automated AES-256 encrypted backups, SHA-256 digests, and automated sandbox restore drills. |
| **Cache & Coordination** | Soft-State | Transient cache loss stalling nodes | Redis 7 Deployment with append-only file (AOF) persistence, graceful circuit-breaker degradation (cache miss falls back transparently to PostgreSQL datastore). |
| **AI/ML Service** | Stateless Worker | Inference pipeline downtime | Independent containerized microservice with health probes, non-root user, and fallback heuristic routing when unavailable. |
| **Traffic Router / GTM** | Coordination State | DNS/Routing split-brain during regional failover | Cross-region failover orchestrator gated by distributed locks with a mandatory 5-minute anti-flapping cooldown. |

---

## 3. Production Deployment Topologies & Environments

SmartLB-AI supports four distinct runtime topologies:

### 3.1 `local` Profile
- **Target:** Developer workstations and sandbox tests.
- **Components:** In-memory or local Docker containers, hot reloading, mocked external payment/cloud feeds.
- **Command:** `docker compose -f docker-compose.yml up`

### 3.2 `prod-single` Profile
- **Target:** Staging, pilot tenants, and lightweight edge appliances.
- **Components:** Single consolidated node running backend, frontend, Postgres, and ML services with resource quotas.

### 3.3 `prod-multi-node` Profile
- **Target:** On-premises bare-metal or multi-VM cloud topologies.
- **Components:** Configured in `docker-compose.prod.yml`:
  - `postgres`: PostgreSQL 16 with persistent volume `postgres-data` and healthcheck.
  - `redis`: Redis 7 with AOF persistence and healthcheck.
  - `backend-1` & `backend-2`: Parallel Spring Boot replicas communicating over internal overlay network.
  - `ml-service`: Python FastAPI inference service.
  - `frontend`: Production Nginx container serving static bundle and load-balancing `/api/` traffic across backend replicas.
- **Command:** `docker compose -f docker-compose.prod.yml up -d`

### 3.4 `k8s` Profile (Kubernetes Production)
- **Target:** Enterprise production Kubernetes (EKS, GKE, AKS, or OpenShift).
- **Hardened Manifests (`k8s/`):**
  - `k8s/backend-deployment.yaml`: Multi-replica backend with readiness (`/actuator/health/readiness`) and liveness probes.
  - `k8s/frontend-deployment.yaml`: Nginx SPA frontend.
  - `k8s/ml-service-deployment.yaml`: ML inference pods.
  - `k8s/postgres-statefulset.yaml`: PostgreSQL StatefulSet with volumeClaimTemplates.
  - `k8s/redis-deployment.yaml`: Redis standalone/sentinel service.
  - `k8s/hpa.yaml`: Horizontal Pod Autoscaler (target 75% CPU, 80% RAM).
  - `k8s/pdb.yaml`: PodDisruptionBudget ensuring `minAvailable: 1` during node drains or rolling upgrades.
  - `k8s/network-policy.yaml`: Zero-trust network segmentation.
  - `k8s/ingress.yaml`: Edge ingress with SSL and rate limiting.

---

## 4. Container Hardening Standards

All Dockerfiles follow enterprise security benchmarks:
1. **Multi-Stage Builds:** Separation of build environment (Maven/Node) from minimal Alpine runtime images.
2. **Non-Root Execution:** Dedicated unprivileged system user (`appuser:appgroup` UID 10001) prevents host privilege escalation.
3. **Explicit Resource Quotas:** Every container defines strict CPU and memory requests and limits.
4. **Persistent Volume Binding:** Stateful services (Postgres, Redis) mount dedicated volume claims; containers remain ephemeral.
5. **Robust Health Checks:** Docker and K8s probes verify HTTP 200 responses before routing inbound traffic.

---

## 5. Stateless Application Design & Distributed State

To support zero-downtime horizontal scaling:
- **Session State:** Fully stateless JWT tokens authenticated on every request; no sticky session dependency.
- **Distributed Coordination:** Scheduled jobs (telemetry flushing, SLA breach checks, health polling) acquire leases via `DistributedCoordinationService` and `DistributedLock` entities in PostgreSQL (`SELECT ... FOR UPDATE` with expiration timestamps).
- **Cache Resilience:** Caching layer operates on a fail-open policy; if Redis becomes unreachable, services log an alert and fall back to PostgreSQL queries without dropping incoming user requests.

---

## 6. Disaster Recovery Engine & Drill Framework

The platform defines 6 foundational disaster scenarios, each with calibrated target recovery objectives:

| Scenario Code | Disaster Scenario Type | Target RTO | Target RPO | Automated Detection & Runbook SOP |
|---|---|---|---|---|
| `APP_CLUSTER_CRASH` | `APPLICATION_CLUSTER_CRASH` | 60 sec | 0 sec | Probes detect pod failures; traffic redirected to healthy standby replicas; Kubernetes scheduler restarts unhealthy pods. |
| `DB_PRIMARY_FAIL` | `DATABASE_PRIMARY_FAILURE` | 120 sec | 10 sec | PostgreSQL standby health probe detects primary loss; automated promotion of streaming replica; connection pool repointed. |
| `REDIS_CACHE_OUTAGE` | `REDIS_CACHE_OUTAGE` | 30 sec | 0 sec | Circuit breaker trips; backend falls back directly to primary datastore; Redis sentinel restarts instance. |
| `REGION_TOTAL_OUTAGE` | `REGION_TOTAL_OUTAGE` | 180 sec | 30 sec | GTM health check fails; primary region marked degraded; traffic shifted to secondary region; anti-flapping guard active. |
| `DATA_CORRUPTION_OR_LOSS` | `DATA_CORRUPTION_OR_LOSS` | 900 sec | 300 sec | Automated integrity alert; latest verified AES-256 snapshot fetched; point-in-time recovery applied. |
| `CREDENTIAL_COMPROMISE` | `CREDENTIAL_COMPROMISE` | 60 sec | 0 sec | Mass revocation trigger; active JWT blacklisting; API keys disabled; emergency notification dispatched. |

### Empirical Drill Execution
Drills are executed via `POST /api/v1/dr/drills` or the UI dashboard. The engine executes the scenario runbook, records actual recovery time, verifies zero data loss, evaluates `rtoMet` and `rpoMet`, and persists audit records in `disaster_recovery_drills`.

---

## 7. Cryptographic Database Backups & Sandbox Restoration Verification

Traditional backup mechanisms fail when corrupted backups go undetected until an emergency occurs. SmartLB-AI guarantees backup validity:

1. **Snapshot Generation:** Automated snapshots generated on schedule or on demand.
2. **AES-256 Encryption & SHA-256 Digest:** Snapshots are encrypted and stamped with a cryptographic SHA-256 checksum stored in `database_backup_records`.
3. **Cryptographic Verification (`POST /api/v1/dr/backups/{uuid}/verify`):** Recalculates the digest against the stored artifact to prove tamper-resistance.
4. **Sandbox Restoration Drills (`POST /api/v1/dr/backups/restore-drill`):** Automatically restores the snapshot into an isolated sandbox environment, validating relational schema integrity across all 28 core tables:
   - `tenants`, `users`, `user_roles`, `websites`, `backend_servers`, `routing_policies`, `telemetry_logs`, `anomalies`, `scaling_actions`, `slas`, `sla_breaches`, `alerts`, `reports`, `deployment_regions`, `global_routing_configurations`, `failover_events`, `subscriptions`, `invoices`, `payment_transactions`, `compliance_audits`, `api_keys`, `webhooks`, `system_metrics`, `incident_records`, `cloud_resources`, `threat_indicators`, `disaster_scenarios`, `database_backup_records`.

---

## 8. Regional Failover Orchestration & Anti-Flapping Policies

Cross-region traffic shifting is orchestrated via `EnterpriseFailoverOrchestrator`:
- **Distributed Lock Acquisition:** Failover operations acquire a cluster-wide lock to prevent concurrent contradictory routing commands.
- **Anti-Flapping Cooldown (300 seconds):** Rapid oscillating failovers between regions can induce cascading system collapse. If a failover occurred within the last 5 minutes, subsequent failovers are rejected unless explicitly flagged with `forceEmergencyFailover=true`.
- **Global Routing Reconfiguration:** Updates `GlobalRoutingConfiguration`, adjusts region priority ranks (`1` = active primary, `2` = standby), and records full audit trail in `failover_events`.

---

## 9. Zero-Downtime Rolling Update & Canary Strategy

For continuous delivery without service interruption:
- **Rolling Strategy:** `maxSurge: 1`, `maxUnavailable: 0` ensures a new replica is running and passes readiness probes before an old replica is terminated.
- **Graceful Termination:** Spring Boot `server.shutdown: graceful` allows in-flight HTTP requests up to 30 seconds to complete cleanly.
- **Database Schema Evolution:** Flyway/Liquibase-compatible forward-compatible migrations (column additions and nullable fields applied before code deployment; column drops deferred).

