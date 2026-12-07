# SmartLB-AI: Multi-Cluster Federation, Active-Active Global Mesh & CRDT Distributed State

## Overview

Stage 8 elevates SmartLB-AI from regional high availability into a **globally distributed, active-active multi-cluster federation mesh** operating across multiple cloud regions (e.g., `us-east-1`, `eu-central-1`, `ap-south-1`). 

By combining **Conflict-Free Replicated Data Types (CRDTs)** with an authenticated **cross-region gossip protocol**, SmartLB-AI guarantees deterministic convergence of rate-limit counters, circuit-breaker states, and malicious IP ban lists even under complete inter-continental network partitions (split-brain scenarios).

---

## 1. Conflict-Free Replicated Data Types (CRDT) Architecture

In a globally distributed active-active mesh, central database transactions introduce unacceptable latency (>150ms cross-region round trips) and single-point-of-failure risks. SmartLB-AI uses state-based CRDTs:

### A. Vector Clocks (`VectorClock.java`)
- Tracks causality and partial order across cluster regions without physical clock synchronization:
  $$\text{merge}(V_A, V_B)[k] = \max(V_A[k], V_B[k])$$
- Supports causality queries: `isAfter()`, `isConcurrentWith()`.

### B. Positive-Negative Counter (`PNCounter.java`)
- Used for distributed rate-limiting buckets and request counters.
- Maintained as two monotonic G-Counters: $P$ (increments) and $N$ (decrements).
- Current distributed value:
  $$V = \sum_{k} P[k] - \sum_{k} N[k]$$
- Commutative, associative, and idempotent state merge:
  $$\text{merge}(P_A, P_B)[k] = \max(P_A[k], P_B[k])$$

### C. Last-Write-Wins Element Set (`LwwElementSet.java`)
- Used for distributed circuit breaker tripped states and tenant malicious IP ban lists.
- Maintains Add-Set $A$ and Remove-Set $R$, mapping elements to logical timestamps.
- Element lookup condition:
  $$e \in S \iff e \in A \land (e \notin R \lor A(e) \ge R(e))$$
- Guarantees deterministic convergence across all regions regardless of message delivery order.

---

## 2. Cross-Region Gossip Protocol & Health Heartbeats

Regional control planes synchronize state periodically via authenticated peer-to-peer endpoints:

- **Sync Endpoint:** `POST /api/v1/federation/sync`
- **Peer Authentication (HMAC-SHA256):**
  Incoming gossip payloads must supply a valid `X-SmartLB-Signature` header:
  ```
  X-SmartLB-Signature: t={unix_epoch_timestamp},v1={hex_encoded_hmac_sha256}
  ```
- **Replay Protection:** Sync requests with timestamps differing by more than 60 seconds ($\pm 60\text{s}$) are rejected with `400 Bad Request`.
- **Peer Discovery & Telemetry:** Regional heartbeats update replication lag gauges, peer health status (`HEALTHY`, `DEGRADED`, `EVACUATED`, `UNREACHABLE`), and causal vector clock sequences in `ClusterPeerRegistry`.

---

## 3. Automated Cross-Region Traffic Evacuation

When a regional cluster fails consecutive health heartbeats or undergoes scheduled maintenance, SmartLB-AI coordinates an automated, zero-downtime traffic drain:

1. **Traffic Weight Evacuation:** The affected cluster's active traffic share is reduced to `0%`.
2. **Proportional Weight Reallocation:** The evacuated traffic percentage is redistributed across remaining healthy peer clusters.
3. **Audit Logging:** An immutable audit record is recorded in `AuditLoggingService` with category `AuditCategory.DEPLOYMENT` and action `CLUSTER_EVACUATED`.
4. **Traffic Rebalance:** Once maintenance is completed, an administrator can trigger `POST /api/v1/federation/clusters/{clusterId}/rebalance` to restore balanced active-active traffic shares.

---

## 4. Multi-Region Terraform Infrastructure

Located in `infra/terraform/modules/federation/`:

- **Amazon Aurora Global Database:** Cross-region storage replication supporting sub-second RPO across regions (`aws_rds_global_cluster`).
- **Amazon Route 53 Latency-Based Routing (LBR):** Anycast DNS mesh records (`mesh.smartlb.ai`) routing incoming client traffic to the nearest healthy regional ALB.
- **Inter-Region VPC Peering:** Private, encrypted AWS backbone VPC peering connections between `us-east-1`, `eu-central-1`, and `ap-south-1` for control plane gossip traffic.

---

## 5. Regional Helm Overlays

Located in `helm/smartlb-ai/`:
- `values-us-east-1.yaml`: Regional control plane overlay for US East (N. Virginia).
- `values-eu-central-1.yaml`: Regional control plane overlay for Europe (Frankfurt).
- `values-ap-south-1.yaml`: Regional control plane overlay for Asia Pacific (Mumbai).

Each overlay configures cluster identity, gossip port, and peer discovery endpoints.

---

## 6. Global Mesh React Management Console

Located at `/federation` in the frontend dashboard:
- **Active-Active Topology Cards:** Real-time view of regional clusters, traffic share progress bars, replication lag in milliseconds, and vector clock sequences.
- **CRDT Convergence Telemetry:** Live counters for PN-Counter rate limit trackers, tripped circuit breakers, and banned IPs.
- **Interactive Evacuation & Rebalance Drill Controls:** Role-gated controls allowing platform administrators to drain regional clusters and rebalance traffic.
