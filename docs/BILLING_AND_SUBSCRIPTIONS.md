# SmartLB-AI: SaaS Subscription Management, Usage Metering & Billing System (Phase 5.8)

## 1. Overview & Architecture

Phase 5.8 establishes SmartLB-AI as a production-ready, subscription-based multi-tenant Software-as-a-Service (SaaS) platform. It provides centralized plan management, lifecycle state transitions, authoritative usage metering, deterministic billing calculations, automated invoice generation, and pluggable payment gateway integration.

```
       [ Client / Tenant ]
               |
               v
  +--------------------------+
  |    Tenant Controller     |
  +--------------------------+
       |             |
       v             v
+--------------+ +-------------------------+
| Subscription | |   Quota Enforcement     | <---- Blocks creation if over quota (HTTP 402)
|   Manager    | +-------------------------+
+--------------+        |              |
       |                v              v
       |         WebsiteService  BackendServerService
       v
+--------------------------+
|  Usage Metering Engine   | <---- Async aggregation from TelemetryCollectorService
+--------------------------+
       |
       v
+--------------------------+
|  Deterministic Billing   |
|   & Invoice Generator    |
+--------------------------+
       |
       v
+--------------------------+
| Payment Gateway Provider | (MockProvider / StripeProvider / RazorpayProvider)
+--------------------------+
```

---

## 2. Default Subscription Plans

All plans, quotas, and feature entitlements are dynamically configurable by platform administrators via database records (`subscription_plans` table) and REST APIs (`/api/v1/admin/plans`).

| Feature / Limit | Free Tier (`free`) | Starter (`starter`) | Professional (`professional`) | Enterprise (`enterprise`) |
|---|---|---|---|---|
| **Monthly Price** | **$0.00** | **$29.00** | **$99.00** | **$299.00** |
| **Max Websites** | 1 | 5 | 20 | Unlimited (`-1`) |
| **Max Backends / Site** | 2 | 10 | 50 | Unlimited (`-1`) |
| **Monthly Included Requests** | 100,000 | 1,000,000 | 10,000,000 | 100,000,000 |
| **Included Bandwidth** | 10 GB | 100 GB | 1 TB | 10 TB |
| **Overage Rate (per 1k reqs)** | $0.1000 | $0.0500 | $0.0300 | $0.0150 |
| **Intelligent AI Routing** | No | No | **Yes** | **Yes** |
| **Predictive Auto-Scaling** | No | No | **Yes** | **Yes** |
| **Anomaly Detection** | No | **Yes** | **Yes** | **Yes** |
| **Custom SLA Tiers** | No | No | **Yes** | **Yes** |
| **Multi-Region GTM** | No | No | No | **Yes** |
| **Priority Support** | No | No | No | **Yes** |

---

## 3. Subscription Lifecycle State Machine

A tenant subscription (`tenant_subscriptions`) progresses through strict lifecycle states:

```
          +------------+
          |   TRIAL    |
          +------------+
                |
                v
          +------------+     (Renewal Failed)     +------------+
          |   ACTIVE   | -----------------------> |  PAST_DUE  |
          +------------+                          +------------+
            |        ^                                  |
            |        | (Reactivate)                     v
            |        |                            +--------------+
            |   +------------+                    | GRACE_PERIOD |
            +-> | SUSPENDED  |                    +--------------+
                +------------+                          |
                     |                                  v
                     v                            +------------+
               +-----------+                      |  EXPIRED   |
               | CANCELLED |                      +------------+
               +-----------+
```

- **Idempotency**: All lifecycle actions (subscribe, upgrade, downgrade, cancel, suspend, reactivate) check pre-conditions and log an immutable audit record in `subscription_history`.
- **Safe Downgrade Policy**: When a tenant downgrades to a plan with lower resource limits than currently consumed, **existing customer resources are NEVER deleted**. Instead, new resource creation is blocked until usage is brought below the new plan limit.
- **Auto-Enrollment**: New tenants registering on SmartLB-AI are automatically provisioned with an `ACTIVE` subscription on the Free plan.

---

## 4. Usage Metering Pipeline

Authoritative usage tracking occurs at the reverse proxy and telemetry flush layers:
1. **Request Tracking**: Total requests, successful (2xx/3xx) requests, and failed requests (4xx/5xx/timeouts/connection errors).
2. **Resource Tracking**: Real-time count of registered websites and backends, recording peak usage within the billing cycle.
3. **Bandwidth Estimation**: Bytes transferred across proxied responses.
4. **Advanced Billable Operations**: AI workload forecast requests, anomaly detection scans, and SLA compliance report generation jobs.
5. **Billing Period Storage**: Aggregated in `usage_aggregates` with unique constraints on `(tenant_id, billing_period_start)`.

---

## 5. Deterministic Billing & Invoices

- **Money Calculations**: Implemented using Java `BigDecimal` with 2 decimal places and `RoundingMode.HALF_UP` to prevent floating-point calculation errors.
- **Overage Calculation**: Ceiling division ensures partial blocks of 1,000 requests are billed accurately:
  $$\text{billableBlocks} = \left\lceil \frac{\text{totalRequests} - \text{monthlyQuota}}{1000} \right\rceil$$
  $$\text{overageFee} = \text{billableBlocks} \times \text{overageRate}$$
- **Immutable Invoices**: Issued bills are assigned a unique invoice number (`INV-YYYYMM-XXXXX`) and cannot be silently altered once generated.
- **HTML Receipts**: Downloadable and printable receipts generated on-demand via `GET /api/v1/tenants/{tenantId}/billing/invoices/{invoiceId}/download`.

---

## 6. Payment Gateway Abstraction & Webhook Verification

SmartLB-AI implements a pluggable `PaymentGatewayProvider` interface:
- **`MockPaymentGatewayProvider`** (Default): Enables rapid local development, CI/CD testing, and simulated order creation without exposing real financial credentials.
- **`StripePaymentGatewayProvider`**: Production-ready implementation featuring HMAC-SHA256 signature verification (`Stripe-Signature`) for webhook event dispatch.
- **`RazorpayPaymentGatewayProvider`**: Indian and international payment integration with signature verification (`X-Razorpay-Signature`).
- **Security Invariants**:
  - Never store raw card numbers, expiry dates, or CVV codes.
  - Server-side verification is mandatory before marking invoices as `PAID`.
  - Webhooks enforce replay attack prevention and idempotency tracking in `payment_transactions`.

---

## 7. REST API Endpoints

### Public Endpoints
- `GET /api/v1/plans` — List active public plans.
- `GET /api/v1/plans/{id}` — Get plan details.
- `POST /api/v1/webhooks/payment/{provider}` — External gateway webhooks.

### Tenant Customer Endpoints
- `GET /api/v1/tenants/{tenantId}/subscription` — View active plan and billing dates.
- `POST /api/v1/tenants/{tenantId}/subscription/select` — Upgrade or switch plans.
- `POST /api/v1/tenants/{tenantId}/subscription/cancel` — Schedule cancellation at period end.
- `GET /api/v1/tenants/{tenantId}/billing/usage` — View current cycle request count and bandwidth.
- `GET /api/v1/tenants/{tenantId}/billing/quotas` — View quota utilization percentages and limits.
- `GET /api/v1/tenants/{tenantId}/billing/invoices` — List past and current invoices.
- `GET /api/v1/tenants/{tenantId}/billing/invoices/{id}/download` — Download HTML invoice receipt.
- `POST /api/v1/tenants/{tenantId}/billing/generate-invoice` — Generate current cycle invoice.
- `POST /api/v1/tenants/{tenantId}/billing/pay` — Initiate payment order.
- `POST /api/v1/tenants/{tenantId}/billing/verify` — Confirm payment settlement.

### Administrator Endpoints (`ROLE_ADMIN`)
- `GET /api/v1/admin/plans` — List all plans (active and inactive).
- `POST /api/v1/admin/plans` — Create new custom plan.
- `PUT /api/v1/admin/plans/{id}` — Update plan pricing and quotas.
- `GET /api/v1/admin/subscriptions` — View all tenant subscriptions.
- `POST /api/v1/admin/subscriptions/{id}/suspend` — Suspend a tenant's subscription.
- `POST /api/v1/admin/subscriptions/{id}/reactivate` — Reactivate a suspended subscription.
- `GET /api/v1/admin/billing/overview` — View MRR, total revenue, active subscriptions, and unpaid balance.

