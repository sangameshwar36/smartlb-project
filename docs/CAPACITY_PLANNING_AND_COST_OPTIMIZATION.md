# SmartLB-AI: Advanced Capacity Planning, FinOps Cost Optimization & Cloud Infrastructure Intelligence (Phase 5.12)

## 1. Executive Summary & Architectural Overview

Phase 5.12 introduces an enterprise-grade **Capacity Planning, FinOps Cost Optimization, and Cloud Infrastructure Intelligence Engine** to SmartLB-AI. Designed for large-scale distributed architectures, this module bridges the gap between predictive traffic forecasting (Phase 5.2/5.3), multi-region traffic routing (Phase 5.7), SaaS subscription billing (Phase 5.8), and site reliability engineering (Phase 5.11).

The architecture separates observed telemetry and allocated resource footprints, establishes multi-horizon demand forecasting, enables zero-mutation What-If simulation modeling, provides decimal-safe multi-cloud cost estimation across four providers (AWS, Azure, GCP, Self-Hosted), attributes direct and shared infrastructure costs to individual tenants, and recommends explainable rightsizing guarded by SLO error budgets.

```
                          ┌────────────────────────────────────────────────────────┐
                          │               SmartLB-AI FinOps Engine                 │
                          └────────────────────────────────────────────────────────┘
                                                       │
                 ┌─────────────────────────────────────┼──────────────────────────────────┐
                 │                                     │                                  │
                 ▼                                     ▼                                  ▼
   ┌───────────────────────────┐         ┌───────────────────────────┐      ┌───────────────────────────┐
   │ Infrastructure Inventory  │         │ Capacity Planning Engine  │      │ Cloud Cost Estimation     │
   │ - Physical / Virtual / OCI│         │ - Multi-Horizon Forecasts │      │ - AWS / Azure / GCP / Bare│
   │ - Allocated vs Observed   │         │ - Real Headroom %         │      │ - BigDecimal Math         │
   │ - Stale Heartbeat Detector│         │ - Overload Risk (4 Tiers) │      │ - Hourly/Daily/Monthly    │
   └───────────────────────────┘         └───────────────────────────┘      └───────────────────────────┘
                 │                                     │                                  │
                 └─────────────────────────────────────┼──────────────────────────────────┘
                                                       │
                 ┌─────────────────────────────────────┴──────────────────────────────────┐
                 │                                                                        │
                 ▼                                                                        ▼
   ┌───────────────────────────┐                                            ┌───────────────────────────┐
   │ What-If Scenario Sim      │                                            │ Tenant Cost Allocation    │
   │ - Traffic Surges (2x-5x)  │                                            │ - Direct vs Shared Split  │
   │ - Replica Failure N-1     │                                            │ - Measured Utilization    │
   │ - Regional Outage Evac    │                                            │ - Gross Margin % vs SaaS  │
   │ - Zero Production Mutation│                                            │ - Proportional Allocation │
   └───────────────────────────┘                                            └───────────────────────────┘
                 │                                                                        │
                 └─────────────────────────────────────┬──────────────────────────────────┘
                                                       │
                                                       ▼
                                         ┌───────────────────────────┐
                                         │ Optimization Center & SRE │
                                         │ - Explainable Rightsizing │
                                         │ - SLO Budget Safeguards   │
                                         │ - Proactive Budget Alerts │
                                         └───────────────────────────┘
```

---

## 2. Infrastructure Resource Inventory

The infrastructure inventory tracks physical machines, virtual compute instances, container runtimes, block volumes, and load balancing planes under SmartLB-AI management.

### Key Capabilities
- **Dual Utilization Tracking**: Separates configured/allocated specs (vCPU cores, memory MB, disk GB, network bandwidth) from measured real-time telemetry (observed CPU %, memory %, active connections).
- **Stale Telemetry Detection**: Automatically flags resources whose telemetry heartbeat exceeds 5 minutes (`ResourceStatus.STALE_TELEMETRY`), preventing outdated metrics from poisoning auto-scaling and capacity models.
- **Reconciliation Layer**: Synchronizes dynamically with `BackendServer` entities, `BackendStateTracker` in-memory states, and the `ContainerInfrastructureAdapter` Docker client.

---

## 3. Multi-Horizon Capacity Planning Engine

SmartLB-AI evaluates expected traffic demand and required instance counts across 5 discrete planning horizons:
- `FIVE_MINUTES`: Immediate burst absorption and container startup lead time.
- `FIFTEEN_MINUTES`: Short-term auto-scaling cooldown horizon.
- `ONE_HOUR`: Hourly peak traffic progression.
- `SIX_HOURS`: Diurnal shift and global traffic redistribution.
- `TWENTY_FOUR_HOURS`: Long-term capacity reservation and diurnal peak planning.

### Headroom & Overload Risk Formulation
The capacity planning engine guarantees that **no synthetic RPS capacity is invented**. Measured baseline capacity is calculated strictly from healthy active instances multiplied by benchmarked safe replica throughput:

$$\text{Capacity}_{\text{total}} = N_{\text{healthy}} \times \text{RPS}_{\text{safe\_replica}}$$

$$\text{Headroom \%} = \frac{\text{Capacity}_{\text{total}} - \text{Demand}_{\text{projected}}}{\text{Capacity}_{\text{total}}} \times 100$$

### Overload Risk Classification
| Headroom % | Risk Tier | Operational Meaning |
|---|---|---|
| $> 25\%$ | `LOW` | Ample buffer; resilient to sudden traffic spikes |
| $10\% \le \text{Headroom} \le 25\%$ | `MODERATE` | Near threshold; auto-scaler warming additional replicas |
| $0\% \le \text{Headroom} < 10\%$ | `HIGH` | Saturated; high risk of queuing delays and latency degradation |
| $< 0\%$ | `CRITICAL` | Severe overload; demand exceeds available capacity; drop/shed load |

---

## 4. What-If Scenario Capacity Simulation Engine

The What-If Simulation Engine executes in-memory capacity and financial projections without mutating production state.

### Supported Scenarios
1. **Traffic Surge (`TRAFFIC_GROWTH`)**: Simulates load increases from 1.2x to 5.0x demand.
2. **Replica Failure (`BACKEND_FAILURE`)**: Simulates immediate loss of 1 to $N$ backend nodes.
3. **Regional Failover (`REGIONAL_FAILOVER`)**: Simulates complete regional evacuation, modeling 100% traffic shift to secondary fallback regions.
4. **Minimum Replica Tuning (`MIN_REPLICA_CHANGE`)**: Evaluates the cost and headroom impact of raising or lowering scaling policy floors.
5. **Multi-Cloud Migration (`PROVIDER_MIGRATION`)**: Computes immediate financial deltas of migrating workloads between AWS, Azure, GCP, and On-Premise.
6. **Memory Pressure Spike (`MEMORY_PRESSURE_SPIKE`)**: Simulates memory-leak conditions triggering reactive horizontal scaling.

---

## 5. Multi-Cloud Cost Estimation Engine

FinOps calculations use strict `BigDecimal` monetary math (`RoundingMode.HALF_UP`) to eliminate floating-point rounding errors.

### Cloud Provider Adapters
- **AWS (`AwsProviderAdapter`)**:
  - Baseline: EC2 `t3.medium` (\$0.0416/hr, 2 vCPU, 4GB RAM)
  - Storage: EBS `gp3` (\$0.080/GB-mo)
  - Load Balancer: AWS Application Load Balancer (\$0.0225/hr + LCU consumption)
  - Egress: \$0.090/GB outbound
- **Azure (`AzureProviderAdapter`)**:
  - Baseline: `Standard_D2s_v5` (\$0.096/hr, 2 vCPU, 8GB RAM)
  - Storage: Premium SSD Managed Disk (\$0.100/GB-mo)
  - Load Balancer: Azure Application Gateway v2 (\$0.035/hr)
  - Egress: \$0.087/GB outbound
- **GCP (`GcpProviderAdapter`)**:
  - Baseline: `e2-medium` (\$0.0335/hr, 2 vCPU, 4GB RAM)
  - Storage: Persistent Disk Balanced (\$0.100/GB-mo)
  - Load Balancer: Cloud Load Balancing forwarding rule (\$0.025/hr)
  - Egress: \$0.085/GB outbound
- **Self-Hosted (`SelfHostedProviderAdapter`)**:
  - Baseline: Amortized bare-metal hardware and datacenter power/cooling (\$0.0150/core-hr, \$0.0020/GB-RAM-hr)
  - Storage: Enterprise NVMe SAN (\$0.030/GB-mo)
  - Load Balancer: Software NGINX/HAProxy plane (\$0.005/hr)
  - Egress: Peered Transit (\$0.010/GB)

---

## 6. Tenant-Level Cost Allocation & Gross Margin Intelligence

To ensure SaaS profitability (Phase 5.8 integration), platform infrastructure costs are allocated to tenants via three selectable FinOps models:

1. **`MEASURED_UTILIZATION`**: Shared load balancers, proxies, and observability clusters are split based on the tenant's relative resource share ($N_{\text{tenant\_res}} / N_{\text{platform\_res}}$).
2. **`REQUEST_VOLUME_PROPORTIONAL`**: Shared platform overhead is distributed proportionally according to the tenant's share of total HTTP request volume.
3. **`DIRECT_OWNERSHIP`**: Dedicated resources are attributed directly; shared management planes are evenly distributed across all tenants.

### Gross Margin Calculation
The engine compares the total allocated cost against the customer's active SaaS subscription plan:

$$\text{Gross Margin (\$)} = \text{Subscription Charge} - (\text{Direct Cost} + \text{Allocated Shared Cost})$$

$$\text{Gross Margin \%} = \frac{\text{Gross Margin (\$)}}{\text{Subscription Charge}} \times 100$$

---

## 7. Cost Optimization & Rightsizing Protected by SLO Safeguards

The Optimization Engine identifies actionable savings while guaranteeing that cost cuts never violate reliability:

### Safeguard Rules
- **Overprovisioned Compute**: Flags instances with CPU $< 15\%$ and RAM $< 30\%$ over continuous monitoring windows.
- **Excessive Minimum Replicas**: Identifies scaling policies with minimum replica floors $> 2$ where demand history never approaches the minimum reservation.
- **SLO Error Budget Safeguard (Phase 5.11 Integration)**:
  - If a tenant's SLO error budget is depleted ($< 25\%$ remaining) or the error burn rate exceeds $1.0\times$, rightsizing recommendations are automatically tagged with `reliabilityRisk = "HIGH"` and appended with a **SAFEGUARD NOTICE** to block aggressive downsizing during incident recovery.

---

## 8. Budget Management & Cost Alerts

- Configurable monthly limits at Tenant, Regional, or Website scopes.
- Proactive alerts dispatched to email or webhooks when current elapsed spend exceeds warning thresholds (e.g. 80%) or forecasted monthly spend exceeds 100%.

---

## 9. REST API Summary

| Endpoint | Method | Role | Description |
|---|---|---|---|
| `/api/v1/capacity/inventory/overview` | `GET` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | Aggregated infrastructure count, specs, and telemetry status |
| `/api/v1/capacity/inventory/resources` | `GET` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | List discovered physical/virtual resources |
| `/api/v1/capacity/inventory/sync` | `POST` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | Reconcile inventory with Docker and live state trackers |
| `/api/v1/capacity/forecast` | `GET` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | Multi-horizon demand, headroom, and overload risk |
| `/api/v1/capacity/simulate` | `POST` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | Execute What-If scenario capacity simulation |
| `/api/v1/cost/estimate` | `GET` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | Multi-cloud cost estimate (AWS, Azure, GCP, Self-Hosted) |
| `/api/v1/cost/allocation` | `GET` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | Tenant-level cost attribution and gross profit margin |
| `/api/v1/cost/recommendations` | `GET` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | List active rightsizing and cost-saving recommendations |
| `/api/v1/cost/recommendations/scan` | `POST` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | Scan fleet for new optimization opportunities |
| `/api/v1/cost/recommendations/{uuid}/status` | `PATCH` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | Approve or dismiss a recommendation |
| `/api/v1/cost/budgets` | `GET` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | List and evaluate active spending budgets |
| `/api/v1/cost/budgets` | `POST` | `TENANT_ADMIN`, `SYSTEM_ADMIN` | Create a new monthly infrastructure budget |

