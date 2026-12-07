# SmartLB-AI: Live Traffic Migration, Canary Routing & Automated Rollback Runbook (Phase 6.8)

## 1. Executive Summary & Architecture Overview

Phase 6.8 establishes production-grade live traffic migration, progressive canary routing, automated SLO-governed rollback, and secure tenant custom domain DNS verification for **SmartLB-AI**.

The architecture decouples traffic migration into two distinct layers:
1. **Edge & Global DNS Layer (Amazon Route 53 & AWS Certificate Manager)**:
   - Automated DNS validation for wildcard platform domains (`*.smartlb.ai`) and tenant custom domains.
   - Route 53 weighted record sets for zero-downtime DNS cutovers.
   - Primary / Secondary active-passive failover routing policies with automated health check monitoring.
2. **Kubernetes Ingress & Application Layer (AWS ALB Ingress / Ingress-Nginx)**:
   - Canary Ingress objects leveraging progressive traffic weights (`canary.weight: 5 → 20 → 50 → 100`).
   - Header-based routing (`X-SmartLB-Canary: true`) enabling internal QA and synthetic smoke testing before routing public user requests.
   - Automated canary analysis via `CanaryEvaluationService` continuously validating three hard SLO gates:
     - **5xx Error Rate Delta**: $\Delta \le 0.50\%$
     - **P99 Latency Regression**: $\Delta_{\text{P99}} \le 25.0\%$ over baseline
     - **Circuit Breaker Status**: 0 tripped instances allowed
   - Sub-second emergency rollback resetting traffic split to 0% and routing 100% of live traffic to the stable release.

---

## 2. Progressive Canary Rollout Workflow

```mermaid
flowchart TD
    A[Trigger Deployment / CI/CD] --> B[Deploy Canary Pods & Service]
    B --> C[Pass Readiness & Liveness Probes]
    C --> D[Stage 0: 0% Public Traffic - QA Header Routing]
    D -->|X-SmartLB-Canary: true| E[Run Automated Smoke Tests]
    E -->|Pass| F[Stage 1: 5% Weight - Initial Canary]
    E -->|Fail| R[Automatic Rollback to 0%]
    F --> G{CanaryEvaluationService SLO Check}
    G -->|5xx Delta > 0.5% OR P99 Regression > 25%| R
    G -->|Healthy| H[Stage 2: 20% Weight - Confidence Validation]
    H --> I{CanaryEvaluationService SLO Check}
    I -->|Threshold Breached| R
    I -->|Healthy| J[Stage 3: 50% Weight - High Load Evaluation]
    J --> K{CanaryEvaluationService SLO Check}
    K -->|Threshold Breached| R
    K -->|Healthy| L[Stage 4: 100% Weight - Full Promotion]
    L --> M[Update Stable Deployment Image]
    M --> N[Drain & Decommission Canary Pods]
```

---

## 3. Pre-Migration DNS TTL Lowering Strategy

Before initiating live DNS cutover or major platform migrations across clusters or regions:

1. **T-72 Hours to T-24 Hours (TTL Lowering)**:
   - Query current NS and SOA records for target domains:
     ```bash
     dig NS smartlb.ai +short
     dig A smartlb.ai +noall +answer
     ```
   - Lower the TTL of apex `A` and wildcard `CNAME` records from default ($300\text{s}$ or $3600\text{s}$) down to **$60\text{s}$**:
     ```hcl
     # infra/terraform/modules/dns/main.tf
     resource "aws_route53_record" "customer_ingress_stable" {
       zone_id = aws_route53_zone.primary.zone_id
       name    = "ingress.${var.domain_name}"
       type    = "CNAME"
       ttl     = 60 # Reduced TTL for cutover agility
       ...
     }
     ```
   - Verify TTL propagation across global recursive resolvers (Google 8.8.8.8, Cloudflare 1.1.1.1):
     ```bash
     dig @8.8.8.8 ingress.smartlb.ai
     dig @1.1.1.1 ingress.smartlb.ai
     ```

2. **T-0 Live Cutover**:
   - Apply weighted Route 53 policy shifting traffic in increments ($90/10 \rightarrow 50/50 \rightarrow 0/100$).
   - Monitor Route 53 health check alarms:
     `SmartLB-Primary-DNS-HealthCheck` (`Type: HTTP`, `Port: 80`, `Path: /actuator/health`, `FailureThreshold: 3`).

3. **T+24 Hours (Post-Cutover Normalization)**:
   - Restore TTLs to standard production values ($300\text{s}$ / $1800\text{s}$) to optimize DNS caching and query costs.

---

## 4. Helm Canary Configuration & Security Hardening

Canary deployments in `helm/smartlb-ai/` adhere strictly to Phase 6.7 Pod Security Standards and Supply Chain Attestation:

- **Immutable Security Context**:
  - `readOnlyRootFilesystem: true`
  - `allowPrivilegeEscalation: false`
  - `capabilities: { drop: ["ALL"] }`
  - `seccompProfile: { type: RuntimeDefault }`
  - `runAsNonRoot: true` (UID: 10001, GID: 10001)
- **Shared Secrets & Configurations**:
  - Injected from AWS Secrets Manager via External Secrets Operator (`smartlb-production-secrets`).
- **NetworkPolicy Compliance**:
  - Ingress and Egress rules explicitly match `app.kubernetes.io/component: backend-canary` to maintain strict network isolation.
- **Graceful Connection Draining**:
  - `terminationGracePeriodSeconds: 30`
  - Pre-stop lifecycle hook sleep ($20\text{s}$) ensuring in-flight reverse proxy requests complete before termination.

### Helm Values Snippet (`values.yaml`):

```yaml
canary:
  enabled: true
  weight: 5
  headerName: "X-SmartLB-Canary"
  headerValue: "true"
  version: "v1.1.0-canary"
  image:
    repository: 123456789012.dkr.ecr.us-east-1.amazonaws.com/smartlb-backend
    tag: v1.1.0-canary
    pullPolicy: IfNotPresent
  replicaCount: 2
```

---

## 5. Automated Rollback Decision Tree & Metric Gating

The `CanaryEvaluationService` queries live telemetry metrics across the baseline stable deployment and the canary deployment:

| Metric Gate | Normal Threshold | Abort Trigger | Automated Action |
| :--- | :--- | :--- | :--- |
| **5xx Error Rate Delta** | $\Delta \le 0.10\%$ | $\Delta > 0.50\%$ | Abort & Split $\to 0\%$ |
| **P99 Latency Regression** | $\le 10.0\%$ over baseline | $> 25.0\%$ over baseline | Abort & Split $\to 0\%$ |
| **Circuit Breaker Status** | Closed (0 open) | Open (Tripped) | Immediate Abort |
| **Pod Readiness Flapping** | 0 unready | $\ge 1$ container restart | Hold / Abort |

### Canary CLI Promotion Script (`scripts/deploy/canary-promote.sh`):

```bash
# Execute automated progression across stages
./scripts/deploy/canary-promote.sh \
  --namespace smartlb-prod \
  --stages "5,20,50,100" \
  --interval 60 \
  --max-error-delta 0.5 \
  --max-latency-regression 25
```

If an anomaly is detected, the script or backend service logs an immutable audit event (`AuditCategory.DEPLOYMENT`, action `CANARY_ROLLBACK_TRIGGERED`) and issues:
```bash
helm upgrade smartlb-ai ./helm/smartlb-ai -n smartlb-prod --reuse-values --set canary.weight=0
```

---

## 6. Custom Domain DNS Verification Runbook

SmartLB-AI enables enterprise tenants to bind vanity domains (e.g., `shop.customer.com`) via automated DNS challenges.

### Lifecycle State Machine:
$$\text{PENDING\_DNS} \xrightarrow[\text{Check}]{\text{SSRF \& DNS Verification}} \text{VERIFIED} \xrightarrow{\text{ALB Binding}} \text{ACTIVE}$$

### Verification Architecture:
1. **Anti-SSRF Gate**: `TargetSecurityValidator` validates that the target hostname is not loopback (`127.0.0.1`), link-local (`169.254.169.254`), private RFC1918, or cloud metadata endpoints.
2. **DNS Verification**:
   - **TXT Challenge**: `_smartlb-challenge.<domain>` matching generated verification token.
   - **CNAME Challenge**: Pointing to `ingress.smartlb.ai`.
3. **Audit Trail**: Every verification attempt is recorded under `AuditCategory.CONFIGURATION`.

---

## 7. Emergency Runbook & Troubleshooting

### Incident: Canary 5xx Spike Detected
1. **Verify Live Split**:
   ```bash
   curl -s -H "Authorization: Bearer $TOKEN" https://api.smartlb.ai/api/v1/canary/status | jq .
   ```
2. **Execute Emergency Abort**:
   ```bash
   curl -X POST https://api.smartlb.ai/api/v1/canary/abort \
     -H "Authorization: Bearer $TOKEN" \
     -H "Content-Type: application/json" \
     -d '{"reason": "Manual operator intervention during 5xx surge"}'
   ```
3. **Inspect Canary Logs**:
   ```bash
   kubectl logs -n smartlb-prod -l app.kubernetes.io/component=backend-canary --tail=100
   ```
