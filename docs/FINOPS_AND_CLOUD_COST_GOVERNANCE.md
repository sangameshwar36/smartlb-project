# SmartLB-AI: Real-Time FinOps, Cloud Cost Telemetry & Tenant Unit Economics (Phase 6.9)

## 1. Executive Overview & FinOps Architecture

Phase 6.9 establishes a real-time **FinOps Governance and Cloud Cost Telemetry Engine** for **SmartLB-AI**.

By integrating cloud infrastructure spend (AWS Cost Explorer telemetry) with real-time tenant request and bandwidth metering (Phase 5.8), the platform transforms raw infrastructure bills into actionable tenant unit economics, gross profit margins, predictive budget forecasting, and approval-gated idle resource pruning.

```mermaid
flowchart LR
    subgraph Cloud Infrastructure
        AWS_CE[AWS Cost Explorer API]
        EKS[Amazon EKS Nodes]
        RDS[Amazon Aurora RDS]
        Redis[Amazon ElastiCache Redis]
        ALB[ALB & CloudFront Egress]
    end

    subgraph FinOps Ingestion Engine
        IRSA[IRSA / smartlb-backend-sa] -->|ce:GetCostAndUsage| Adapter[AwsCostExplorerAdapter]
        Sim[SimulatedCloudCostAdapter] --> Adapter
        Adapter --> Ingestion[CloudCostIngestionService]
    end

    subgraph Telemetry & SaaS Metering
        Usage[UsageMeteringService] --> Ingestion
        Subs[TenantSubscriptionRepository] --> Ingestion
    end

    subgraph Economics & Guardrails
        Ingestion --> Summary[Executive FinOps Summary]
        Ingestion --> UnitEcon[Per-Tenant Unit Economics]
        Ingestion --> Guardrails[SpendAnomalyGuardrailService]
        Guardrails -->|>20% Surge| Alert[AlertingService / Cooldown Dedup]
        Guardrails -->|Dry-Run Lock| Pruning[Approval-Gated Idle Pruning]
    end
```

---

## 2. Multi-Tenant Cost Allocation & Margin Mathematical Models

SmartLB-AI allocates shared cloud infrastructure (ALB ingress, proxy routing pods, central Redis cache) and direct dedicated tenant workloads (backend server instances, dedicated DB schemas) using deterministic cost-attribution formulas.

### 2.1 Per-Tenant Allocated Cost Formulation:

$$\text{Allocated Total Cost}_i = \text{Direct Compute}_i + \text{Shared Overhead}_i$$

Where $\text{Shared Overhead}_i$ is computed based on one of three selectable allocation models:

1. **Request Volume Proportional (Default)**:
   $$\text{Shared Overhead}_i = \text{Platform Shared Pool} \times \left( \frac{\text{Requests}_i}{\sum_{k} \text{Requests}_k} \right)$$
2. **Measured Resource Utilization**:
   $$\text{Shared Overhead}_i = \text{Platform Shared Pool} \times \left( \frac{\text{Active Backends}_i}{\sum_{k} \text{Active Backends}_k} \right)$$
3. **Equal Tenant Partitioning**:
   $$\text{Shared Overhead}_i = \frac{\text{Platform Shared Pool}}{N_{\text{tenants}}}$$

### 2.2 SaaS Gross Margin & Efficiency Key Performance Indicators:

- **Net Gross Profit**:
  $$\text{Gross Profit}_i = \text{SaaS Monthly Revenue}_i - \text{Allocated Total Cost}_i$$
- **Gross Margin Percentage**:
  $$\text{Gross Margin \%}_i = \left( \frac{\text{Gross Profit}_i}{\text{SaaS Monthly Revenue}_i} \right) \times 100$$
- **Cost per Million Ingress Requests**:
  $$\text{Cost per Million Reqs}_i = \frac{\text{Allocated Total Cost}_i}{\text{Requests}_i / 1{,}000{,}000}$$

---

## 3. Terraform IAM IRSA Least-Privilege Architecture

The SmartLB-AI backend application pod operates on AWS EKS with **Zero Static Credentials**. All AWS Cost Explorer queries authenticate via **IAM Roles for Service Accounts (IRSA)** bound to the Kubernetes ServiceAccount `smartlb-backend-sa`.

### IAM Policy Snippet (`infra/terraform/modules/iam/main.tf`):

```hcl
resource "aws_iam_policy" "backend_app_policy" {
  name        = "${var.project_name}-${var.environment}-backend-policy"
  description = "Allows SmartLB backend to read its configuration secrets, S3 backups, and FinOps telemetry"

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      ...
      {
        Effect = "Allow"
        Action = [
          "ce:GetCostAndUsage",
          "ce:GetCostForecast",
          "ce:GetDimensionValues"
        ]
        Resource = ["*"] # Cost Explorer is an account-level AWS service
      }
    ]
  })
}
```

---

## 4. Spend Anomaly Detection & Guardrail Runbook

### 4.1 Trigger Criteria:
An automated anomaly is flagged whenever the current daily spend exceeds the rolling 7-day average baseline by **$\ge 20.0\%$**:

$$\Delta_{\text{spend}} = \frac{\text{Spend}_{\text{today}} - \overline{\text{Spend}}_{7\text{d}}}{\overline{\text{Spend}}_{7\text{d}}} \times 100 > 20.0\%$$

### 4.2 Deduplication & Alert Delivery:
- **Alert Type**: `AlertType.FINOPS_SPEND_ANOMALY` (`Severity: WARNING`).
- **Deduplication Key**: `finops-spend-spike-<tenantId|platform>-<YYYY-MM-DD>`.
- **Cooldown**: 15 minutes alert cooldown enforced by `AlertingService`.
- **Audit Event**: Recorded under `AuditCategory.CONFIGURATION` with action `FINOPS_SPEND_SPIKE_DETECTED`.

---

## 5. Approval-Gated Idle Resource Pruning Safety Policy

To prevent uncontrolled budget depletion without risking production availability:

1. **Idle Resource Criteria**:
   - Backend servers in inactive pools with 0 requests for $> 7\text{ days}$.
   - Over-provisioned compute instances with observed CPU utilization $< 15\%$ and Memory $< 30\%$.
2. **Mandatory Dry-Run Default**:
   - Every API invocation to `/api/v1/finops/recommendations/{uuid}/apply` enforces `dryRun = true` by default.
   - Dry-run verification calculates exact reclaimable monthly savings ($\$/\text{mo}$) and verifies the target resource without altering production state.
3. **Active Pruning Execution**:
   - Active pruning requires explicit parameter `dryRun=false` and platform `ADMIN` role.
   - Generates an immutable audit trail (`FINOPS_RECOMMENDATION_APPLIED`).
