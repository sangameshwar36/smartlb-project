# SmartLB-AI — Advanced Observability, SRE & Operational Intelligence (Phase 5.11)

## 1. Executive Summary & Architecture Overview

Phase 5.11 elevates **SmartLB-AI** from an autonomous load balancer to an enterprise-grade, site reliability engineered platform with end-to-end operational visibility. Built upon the three core pillars of observability—**Metrics**, **Traces**, and **Logs**—alongside algorithmic **SLO/Error Budget tracking** and **Multi-Signal Incident Correlation**, the platform provides operators, SREs, and multi-tenant customers with deep operational transparency.

```
                              Incoming Traffic
                                     │
                    ┌────────────────▼────────────────┐
                    │  W3C TraceContext Ingress       │
                    │  (traceparent, X-Trace-Id)      │
                    └────────────────┬────────────────┘
                                     │
           ┌─────────────────────────┼─────────────────────────┐
           ▼                         ▼                         ▼
   ┌──────────────┐          ┌──────────────┐          ┌──────────────┐
   │ 1. METRICS   │          │  2. TRACES   │          │   3. LOGS    │
   │ (Micrometer/ │          │ (W3C Spans,  │          │ (Structured  │
   │  Prometheus) │          │  Ring Buffer)│          │  + Redaction)│
   └───────┬──────┘          └───────┬──────┘          └───────┬──────┘
           │                         │                         │
           └─────────────────────────┼─────────────────────────┘
                                     │
                    ┌────────────────▼────────────────┐
                    │   SRE Operational Intelligence  │
                    ├─────────────────────────────────┤
                    │ • SLOs & Error Budgets          │
                    │ • Incident Correlation Engine   │
                    │ • JVM & HikariCP Diagnostics    │
                    │ • Multi-Channel Alert Adapters  │
                    └─────────────────────────────────┘
```

---

## 2. Pillar 1: Metrics & Micrometer Instrumentation

SmartLB-AI integrates `io.micrometer:micrometer-registry-prometheus` directly into the Spring Boot 4 / Java 21 runtime.

### 2.1 Bounded Cardinality Guarantees
To prevent time-series cardinality explosions in Prometheus, metric tags are strictly bounded:
- `method`: HTTP verbs (`GET`, `POST`, `PUT`, `DELETE`, etc.)
- `domain`: Registered website domain (or `unknown`)
- `status_class`: Coarse-grained status categories (`2xx`, `3xx`, `4xx`, `5xx`)

> [!IMPORTANT]
> Unconstrained attributes (full URIs, query strings, user IDs, IP addresses, or UUIDs) are **never** used as metric tag values.

### 2.2 Core Metric Catalog

| Metric Name | Type | Unit | Description | Tags |
|---|---|---|---|---|
| `smartlb.requests.total` | Counter | Requests | Count of all load-balanced requests | `method`, `domain`, `status_class` |
| `smartlb.request.duration.seconds` | Timer | Seconds | Latency distribution with P50, P95, P99 percentiles | `domain`, `status_class` |
| `smartlb.requests.active` | Gauge | Requests | Instantaneous concurrent in-flight proxy requests | None |
| `smartlb.routing.decisions.total` | Counter | Decisions | Routing decisions executed per strategy algorithm | `strategy`, `domain` |
| `smartlb.backend.errors.total` | Counter | Errors | Upstream connection failures, resets, and timeouts | `backend_id`, `error_type` |

### 2.3 Prometheus Scrape Target & Sample PromQL

The standard Prometheus endpoint is exposed at:
```http
GET /actuator/prometheus
```

#### PromQL Sample Queries:
- **Request Rate per Second (RPS):**
  ```promql
  sum(rate(smartlb_requests_total[1m])) by (domain, status_class)
  ```
- **Error Rate Percentage (5xx):**
  ```promql
  sum(rate(smartlb_requests_total{status_class="5xx"}[5m])) / sum(rate(smartlb_requests_total[5m])) * 100
  ```
- **P95 Latency by Domain:**
  ```promql
  histogram_quantile(0.95, sum(rate(smartlb_request_duration_seconds_bucket[5m])) by (le, domain))
  ```

---

## 3. Pillar 2: Distributed Tracing & W3C TraceContext

SmartLB-AI implements the **W3C TraceContext** standard (`traceparent` header).

### 3.1 TraceContext Format
```
traceparent: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01
              │  └───────────────┬──────────────┘ └───────┬──────┘ └─ Sampled Flag (01)
              │                  │                        └───────── Span ID (16 hex chars)
              │                  └────────────────────────────────── Trace ID (32 hex chars)
              └───────────────────────────────────────────────────── Version (00)
```

### 3.2 Request Execution Waterfall Spans

Each incoming request traces distinct execution stages:
1. `gateway.ingress`: Request entry, path extraction, and header decoding.
2. `website.resolve`: Host / domain resolution to tenant website.
3. `routing.strategy`: Evaluation of active routing policy (Round Robin, Weighted, Least Connections, Intelligent).
4. `backend.select`: Selection of healthy backend replica from eligible pool.
5. `upstream.proxy`: HTTP connection, socket transfer, and response receipt from upstream backend.

### 3.3 Outgoing Trace Propagation
When proxying to upstream backend servers, SmartLB-AI forwards:
- `traceparent`: Child span context derived from the current request.
- `X-Trace-Id`: Hexadecimal correlation trace identifier.
- `X-Forwarded-For` / `X-Forwarded-Proto`: Proxy transmission headers.

### 3.4 Bounded Ring-Buffer Trace Repository
Traces are captured in-memory using `TraceRepositoryService` backed by a concurrent ring buffer (default capacity: 2000 traces).
- Fast lookup by `traceId` in $O(1)$ time.
- Filterable by `tenantId`, `websiteId`, and `errorsOnly`.

---

## 4. Pillar 3: Centralized Structured Logging & Zero-Trust Redaction

Structured JSON logs provide unified correlation across distributed services.

### 4.1 Structured Log Entry Schema
```json
{
  "id": "log-7b81b2e2-9b23-4e4b-90e8-0bfa7d0e4f50",
  "timestamp": "2026-11-13T10:15:30.120Z",
  "level": "INFO",
  "serviceName": "smartlb-reverse-proxy",
  "environment": "production",
  "tenantId": 10,
  "websiteId": 100,
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "spanId": "00f067aa0ba902b7",
  "operationName": "proxy.forward",
  "eventType": "request.completed",
  "message": "Forwarded request to backend-1 with status 200",
  "metadata": {
    "backendUrl": "http://10.0.1.5:8080",
    "httpMethod": "GET"
  }
}
```

### 4.2 Automated Sensitive Credential Redaction
`LogRedactionHelper` automatically intercepts and sanitizes sensitive data before writing:
- **API Keys (`slb_live_...` / `slb_test_...`)**: Masked to `[REDACTED_API_KEY]`
- **Webhook Secrets (`whsec_...`)**: Masked to `[REDACTED_WEBHOOK_SECRET]`
- **JWT Tokens (`ey...`)**: Masked to `[REDACTED_JWT]`
- **JSON Passwords / Secrets**: `{"password": "[REDACTED_PASSWORD]"}`
- **Bearer Tokens**: `Bearer [REDACTED_TOKEN]`

---

## 5. SRE Site Reliability Engineering: SLOs & Error Budgets

SmartLB-AI includes a real-time SLO evaluation engine based on Google SRE practices.

### 5.1 Mathematical Formulations

#### Service Level Indicator (SLI)
$$\text{SLI}_{\text{Availability}} = \frac{\text{Total Requests} - \text{Failed Requests (5xx)}}{\text{Total Requests}} \times 100\%$$

#### Permitted Error Rate
$$\text{Permitted Error Rate} = 100\% - \text{Target SLO } (\text{e.g., } 100\% - 99.9\% = 0.10\%)$$

#### Remaining Error Budget Percentage
$$\text{Consumed Budget} = \frac{\text{Failed Requests}}{\text{Total Requests} \times (\text{Permitted Error Rate} / 100)}$$
$$\text{Remaining Error Budget \%} = \max\left(0, (1 - \text{Consumed Budget}) \times 100\right)$$

#### Error Budget Burn Rate
$$\text{Burn Rate} = \frac{\text{Actual Error Rate}}{\text{Permitted Error Rate}}$$
- $\text{Burn Rate} \le 1.0$: Error budget consumption is within acceptable limits.
- $\text{Burn Rate} > 1.0$: Rapid budget consumption (early breach alert triggered).

---

## 6. Incident Correlation Engine

Rather than inundating on-call engineers with hundreds of isolated alerts, `IncidentCorrelationEngine` groups related signals:
1. **Aggregates Active Signals**:
   - `LATENCY_EXCEEDED` and `HIGH_TRAFFIC` alerts.
   - Circuit breakers in `OPEN` or `HALF_OPEN` state.
   - Upstream backend connection errors.
2. **Generates Root Cause Hypotheses**:
   - *Upstream Saturation*: Elevated latency + open circuits + high throughput.
   - *Connection Refused*: Connection failures on specific ports + health check timeouts.
   - *Cascading Circuit Breaker Trips*: Multiple backends isolated within a cluster.
3. **Recommends SRE Remediation Actions**:
   - Automated horizontal scaling.
   - Circuit breaker threshold adjustments.
   - Upstream service health verifications.

---

## 7. Multi-Channel Alert Notification Dispatcher

Alerts and correlated incidents are dispatched through pluggable channel adapters:
- **`EMAIL`**: Formatted incident summaries with root cause hypothesis.
- **`SLACK`**: Markdown webhook payloads with severity color indicators.
- **`WEBHOOK`**: Signed HTTP payloads bridged to Phase 5.10 developer webhooks (`security.alert.created`, `backend.failed`).

---

## 8. Frontend SRE Operational Intelligence Dashboard

The frontend includes a dedicated page at `/observability` with 7 specialized views:

1. **Global Overview**:
   - KPI cards: Healthy/Unhealthy Backends, Open Circuit Breakers, Active Alerts, Correlated Incidents.
   - Real JVM Heap utilization bar and GC metrics.
   - Real HikariCP connection pool utilization bar.
   - SRE Automated Diagnostic Recommendations.
2. **Distributed Tracing (Trace Explorer)**:
   - Trace search by 32-character `traceId`.
   - Error filter and pagination.
   - Interactive waterfall modal visualizing span hierarchy, timing offsets, and metadata tags.
3. **Structured Logs (Log Explorer)**:
   - Full-text search and log level filters (`INFO`, `WARN`, `ERROR`, `DEBUG`).
   - Trace correlation links.
   - Masked credential validation badge.
4. **Reliability & SLOs**:
   - Target vs Actual SLI display.
   - Dynamic Error Budget remaining gauge with color thresholds (>50% green, 20-50% yellow, <20% red).
   - Real-time Burn Rate indicator with Fast-Burn warning.
5. **Incident Correlation Center**:
   - High-severity incident cards with root cause hypotheses.
   - Contributing factors and affected components pills.
   - Actionable remediation checklist.
6. **JVM & Infrastructure**:
   - Live JVM heap/non-heap memory, thread count, peak threads, GC collection counts, and total pause ms.
   - HikariCP active, idle, total connections, and awaiting threads.
7. **Prometheus Metrics**:
   - Direct link to `/actuator/prometheus`.
   - Documentation of metric names, types, and tag constraints.

---

## 9. Verification & Test Coverage Summary

| Test Category | Suite / Class | Tests | Status |
|---|---|---|---|
| **W3C TraceContext** | `TraceContextTest` | 4 | PASSED |
| **Trace Repository Buffer** | `TraceRepositoryServiceTest` | 2 | PASSED |
| **Credential Redaction** | `LogRedactionHelperTest` | 4 | PASSED |
| **Structured Logging** | `StructuredLogServiceTest` | 2 | PASSED |
| **SLO & Error Budget Math** | `SloEngineServiceTest` | 2 | PASSED |
| **Incident Correlation** | `IncidentCorrelationEngineTest` | 1 | PASSED |
| **Observability REST API** | `ObservabilityControllerTest` | 3 | PASSED |
| **Frontend SRE Dashboard** | `Observability.test.jsx` | 6 | PASSED |
| **Full Backend Regression** | All suites (Phases 1 — 5.11) | 402 | PASSED (0 Failures) |
| **Full Frontend Regression** | All 14 test suites | 48 | PASSED (0 Failures) |

