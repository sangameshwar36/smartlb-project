# SmartLB-AI: Multi-Region High Availability & Global Traffic Management (Phase 5.7)

## 1. Executive Architecture Overview

SmartLB-AI's Multi-Region Architecture extends the platform from single-datacenter operation to geographically distributed, fault-tolerant global operation. 

The architecture maintains a strict distinction between two routing tiers:
1. **Global Traffic Management (GTM) Layer**: Selects the optimal SmartLB-AI regional deployment cluster (`DeploymentRegion`) to receive incoming customer traffic.
2. **Regional Load Balancing (Proxy) Layer**: Selects the specific upstream backend server within that regional cluster using local routing strategies (Round Robin, Least Connections, Intelligent ML).

```
                            [ Client Traffic ]
                                    |
                                    v
                     +------------------------------+
                     | Global Anycast / Geo-DNS GTM |
                     | (Primary/Latency/Weighted)   |
                     +------------------------------+
                       /            |             \
                      /             |              \
      [US-East Traffic]      [EU Traffic]      [AP Traffic]
             |                      |                      |
             v                      v                      v
     +---------------+      +---------------+      +---------------+
     |  Region: US   |      |  Region: EU   |      |  Region: AP   |
     | (us-east-1)   |      | (eu-central-1)|      | (ap-south-1)  |
     | SmartLB-AI LB |      | SmartLB-AI LB |      | SmartLB-AI LB |
     +---------------+      +---------------+      +---------------+
       |     |     |          |     |     |          |     |     |
      [Local Backends]       [Local Backends]       [Local Backends]
```

---

## 2. Core Entities & Database Schema

### 1. `deployment_regions`
Stores the regional cluster configuration and live capacity:
- `region_id`: Unique identifier (e.g., `us-east-1`, `eu-central-1`, `ap-south-1`).
- `name`: Display name (e.g., `US East (N. Virginia)`).
- `geographic_location`: Continental region.
- `public_entry_point`: Public ingress URL (e.g., `https://us-east.smartlb.net`).
- `management_endpoint`: Regional health check endpoint (`https://us-east.smartlb.net/actuator/health`).
- `status`: Regional lifecycle state (`ACTIVE`, `DEGRADED`, `UNAVAILABLE`, `MAINTENANCE`, `DISABLED`).
- `priority`: Failover priority order (1 is highest).
- `weight`: Traffic allocation weight for `WEIGHTED` GTM strategy.
- `max_rps_capacity` & `current_rps`: Capacity bounds.
- `current_health_score` & `consecutive_failures`: Real-time health metrics.

### 2. `global_routing_configurations`
Defines website-specific or platform-wide GTM policies:
- `strategy`: GTM routing strategy.
- `primary_region_id` & `secondary_region_id`: Primary and backup region IDs.
- `failover_threshold`: Consecutive failure count required before initiating failover (default: 3).
- `cooldown_seconds`: Minimum interval between consecutive failover operations (default: 300s).

### 3. `failover_events`
Immutable audit log of all regional failovers:
- `source_region_id` & `target_region_id`.
- `trigger_reason`: `HEALTH_CHECK_FAILURE`, `LATENCY_SPIKE`, `CAPACITY_EXHAUSTION`, `MANUAL_OVERRIDE`, `MAINTENANCE`.
- `status`: `DETECTED`, `VALIDATING`, `INITIATED`, `IN_PROGRESS`, `SUCCEEDED`, `FAILED`, `REVERSED`.
- `evidence_json`: Telemetry snapshots and error logs triggering the failover.
- `initiated_at`, `completed_at`, `reversed_at`.

### 4. `distributed_locks`
Database-backed lease lock for cross-instance coordination without requiring Redis:
- `lock_key`: Unique resource identifier (e.g., `GLOBAL_HEALTH_CHECK_LEADER`).
- `locked_by`: Host identifier/pod name holding the lease.
- `acquired_at` & `expires_at`: UTC timestamps enforcing automatic lease expiry.

---

## 3. Global Traffic Management (GTM) Strategies

| Strategy | Description | Best Use Case |
|---|---|---|
| `PRIMARY_SECONDARY` | Routes 100% of traffic to the designated primary region; automatically reroutes to the secondary region if primary is unhealthy. | Standard high-availability active-passive setups. |
| `LATENCY_AWARE` | Routes client traffic to the region with the lowest observed latency and healthy status score. | Worldwide consumer-facing applications prioritizing responsiveness. |
| `WEIGHTED` | Proportional traffic distribution across all active regions based on configured regional weights. | Phased regional migrations, canary rollouts, multi-region capacity balancing. |
| `CAPACITY_AWARE` | Routes to the region with highest available headroom (`(maxRpsCapacity - currentRps) / maxRpsCapacity`). | Flash-sale and bursty workloads where capacity exhaustion is a risk. |
| `FAILOVER` | Direct fallback mode selecting the highest-priority healthy region. | Disaster recovery and emergency regional maintenance operations. |

---

## 4. Automatic Regional Failover Engine

### Failure Debounce & Protection
1. **Consecutive Failure Debounce**: Failover is triggered only after `failover_threshold` (e.g., 3) consecutive regional health check failures, preventing flapping on transient network blips.
2. **Cooldown Guardrail**: Once a failover occurs, a cooldown window (default: 300 seconds) prevents immediate re-triggering.
3. **Destination Capacity Verification**: Before initiating failover, the engine verifies that the target region has $\ge 20\%$ available capacity headroom to absorb diverted traffic without cascading failure.

### Safe Reversal (Failback)
When a degraded or unavailable primary region recovers (sustaining 100% health score across monitoring intervals), an administrator can reverse the failover via:
`POST /api/v1/admin/failover/{failoverId}/reverse`
This safely updates the failover status to `REVERSED` and restores the original primary routing target.

---

## 5. Distributed Coordination Mechanism

In a multi-region or multi-instance deployment, background tasks (such as regional health probing and auto-scaling decisions) must execute on only one leader instance at a time to prevent split-brain actions.

SmartLB-AI implements **PostgreSQL Lease Locks**:
- Table: `distributed_locks`
- Method: `acquireLock(lockKey, nodeId, ttlSeconds)`
- Heartbeat: Background tasks acquire an atomic lease with expiration (`expires_at = now() + ttl`).
- Automatic Takeover: If a leader node crashes, expired leases (`expires_at <= now()`) are safely purged or overwritten by competing nodes.
- Zero extra infrastructure: Leverages existing ACID transactions in PostgreSQL without introducing Redis clusters.

---

## 6. Multi-Region Disaster Recovery & Database Synchronization

SmartLB-AI uses **Neon Serverless PostgreSQL**:
- **Continuous WAL Archiving**: Transactions stream continuously to cloud storage.
- **Cross-Region Read Replicas**: Allows low-latency read operations across global regions.
- **Zero-Copy Point-In-Time Branching**: Instant creation of independent database branches for testing recovery without touching production.
- **Cold Backup Redundancy**: Nightly compressed pg_dump archives with SHA-256 integrity verification (`./scripts/db/backup.sh`).

---

## 7. REST API Reference

### Tenant Endpoints
- `GET /api/v1/regions` — List permitted active regions.
- `GET /api/v1/tenants/{tenantId}/regions/analytics` — Tenant cross-region request volume and latency breakdown.

### Administrator Endpoints
- `GET /api/v1/admin/regions` — List all configured regions with capacity and health details.
- `POST /api/v1/admin/regions` — Register a new deployment region.
- `PUT /api/v1/admin/regions/{regionId}` — Update region configuration.
- `POST /api/v1/admin/regions/{regionId}/maintenance` — Toggle region maintenance mode.
- `GET /api/v1/admin/global-routing/config` — View current GTM routing policy.
- `POST /api/v1/admin/global-routing/config` — Update GTM routing policy.
- `POST /api/v1/admin/global-routing/decision` — Simulate and dry-run GTM routing decision.
- `GET /api/v1/admin/failover/history` — Query paginated failover audit log.
- `POST /api/v1/admin/failover/manual` — Trigger manual emergency failover.
- `POST /api/v1/admin/failover/{failoverId}/reverse` — Reverse a failover and restore traffic.

