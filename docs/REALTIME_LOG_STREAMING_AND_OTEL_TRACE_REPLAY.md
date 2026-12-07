# Stage 9: Real-Time Log Streaming, OpenTelemetry Collector & Distributed Trace Replay

## 1. Executive Overview

**SmartLB-AI Stage 9** extends the enterprise observability layer with low-latency live log tail streaming over Server-Sent Events (SSE), OpenTelemetry (OTEL) OTLP telemetry exporting with intelligent tail-based error and latency sampling, and an interactive 6-hop Distributed Trace Waterfall and What-If Replay Engine.

```
                              [ Live Request Traffic / Edge Ingress ]
                                                 │
                                                 ▼
                 ┌─────────────────────────────────────────────────────────────┐
                 │       SmartLB-AI HTTP Reverse Proxy & Telemetry Engine      │
                 └───────┬──────────────────────┬──────────────────────┬───────┘
                         │                      │                      │
             [ Real-Time SSE Tail ]     [ OpenTelemetry OTLP ]    [ Trace Waterfall ]
                         │                      │                      │
                         ▼                      ▼                      ▼
                 ┌───────────────┐      ┌───────────────┐      ┌───────────────┐
                 │ LogRedaction  │      │ Tail-Based    │      │ 6-Hop Latency │
                 │ Zero-Trust PII│      │ Error & Spike │      │ Waterfall &   │
                 │ Masking Engine│      │ Sampling (100%│      │ What-If Rule  │
                 └───────┬───────┘      │ 5xx / >=500ms)│      │ Replay Engine │
                         │              └───────┬───────┘      └───────┬───────┘
                         ▼                      ▼                      ▼
                 [ React Studio  ]      [ OTel Collector]      [ Replay Diff   ]
                 (Live SSE Tail)        (4317/4318 gRPC)       (Root-Cause Sim)
```

---

## 2. Core Architectural Components

### 2.1 Real-Time Server-Sent Events (SSE) Log Stream Service
- **Service**: `RealTimeLogStreamService.java`
- **Controller**: `ObservabilityStreamController.java` (`GET /api/v1/tenants/{tenantId}/observability/logs/stream`)
- **Key Features**:
  1. **Non-blocking Reactive Stream**: Emits structured proxy access and control-plane log events via HTTP SSE (`text/event-stream`).
  2. **Zero-Trust PII Redaction**: Every log message and contextual JSON payload is dynamically passed through `LogRedactionHelper.redact()` before transmission. Sensitive credentials (`Bearer eyJ...`, `api_key=...`, passwords, credit cards, AWS secret keys) are masked with `[REDACTED]`.
  3. **Ring-Buffer Replay**: Maintains a per-tenant ring buffer of the last 100 log events. New SSE subscribers immediately receive historical logs within their buffer window upon connecting, ensuring seamless operational continuity without blank consoles.
  4. **Multi-Dimension Filtering**: Supports real-time server-side filtering on log `severity` (INFO, WARN, ERROR), `service`, and `traceId`.

### 2.2 OpenTelemetry OTLP Bridge & Tail-Based Error Sampling
- **Service**: `OtelTelemetryBridgeService.java`
- **Key Features**:
  1. **W3C Distributed Trace Context**: Formats traces adhering to W3C TraceContext standards (`traceparent: 00-{traceId}-{spanId}-01`).
  2. **OTLP/HTTP Exporter**: Dispatches telemetry batches to OpenTelemetry Collectors (`http://otel-collector:4318/v1/traces`).
  3. **Intelligent Tail-Based Sampling**:
     - Baseline head-sampling: Configurable baseline probabilistic rate (default 10% sampling for normal 2xx traffic).
     - **Forced 100% Tail-Sampling**: Unconditionally forces 100% capture of any trace containing HTTP 5xx errors or latency spikes exceeding the SLA threshold ($\ge 500\text{ms}$), guaranteeing zero uncaptured production incidents.
  4. **Resilient Non-Blocking Batching**: Telemetry spans are queued in bounded memory buffers and flushed asynchronously, preventing any impact on edge proxy throughput. Graceful fallback mode ensures proxy availability when OTel collectors are temporarily unreachable.

### 2.3 Distributed Trace Waterfall & What-If Replay Engine
- **Service**: `TraceReplayService.java`
- **Controller**: `ObservabilityStreamController.java`
  - `GET /api/v1/tenants/{tenantId}/observability/traces/{traceId}/waterfall`
  - `POST /api/v1/tenants/{tenantId}/observability/traces/{traceId}/replay`
- **Key Features**:
  1. **6-Hop End-to-End Latency Reconstruction**:
     Reconstructs end-to-end request journeys across 6 granular execution stages:
     - Hop 1: Ingress Gateway & TLS Termination
     - Hop 2: Programmable L7 Edge Rule Evaluation
     - Hop 3: Bot Scoring & Client Fingerprinting
     - Hop 4: AI/ML Workload Prediction Inference
     - Hop 5: Backend Server Selection & Routing Strategy
     - Hop 6: Upstream Backend Proxy Execution
  2. **Automated Bottleneck Detection**: Automatically identifies and highlights the span contributing the largest percentage of total request latency.
  3. **Deterministic What-If Replay Simulator**:
     Allows SREs to take any historical production trace and re-simulate its execution against newly deployed or draft L7 Edge Rules (`POST .../replay`). Generates a side-by-side comparison showing whether the updated rules would have allowed, blocked, rate-limited, or transformed the request, enabling safe rule deployment and rapid incident post-mortems.

---

## 3. Kubernetes & Terraform Infrastructure

### 3.1 Hardened OpenTelemetry Collector Manifest
- **Manifest**: `helm/smartlb-ai/templates/otel-collector.yaml`
- **Security Hardening**:
  - Pod Security Standard: `restricted` compliance.
  - `runAsNonRoot: true`, `readOnlyRootFilesystem: true`, `allowPrivilegeEscalation: false`.
  - Capabilities dropped: `ALL`.
  - Seccomp profile: `RuntimeDefault`.
  - Standard resource limits and requests (`cpu: 200m/500m`, `memory: 256Mi/512Mi`).

### 3.2 NetworkPolicy Egress Hardening
- **Manifest**: `helm/smartlb-ai/templates/networkpolicy.yaml`
- SmartLB-AI backend pods are explicitly granted egress access to `app.kubernetes.io/component: otel-collector` over gRPC port `4317` and HTTP port `4318`.

### 3.3 CloudWatch Observability Retention
- **Terraform**: `infra/terraform/modules/security/compliance.tf`
- Manages dedicated AWS CloudWatch Log Groups for OpenTelemetry Collector logs and proxy access logs with compliant 90-day retention policies and KMS customer-managed encryption keys.

---

## 4. Frontend: Trace & Log Studio UI

- **Route**: `/telemetry-studio`
- **Source**: `frontend/src/pages/TraceAndLogStudio.jsx`
- **Features**:
  1. **Real-Time Log Tail Console**:
     - Connects directly to backend SSE endpoint with automated reconnection.
     - Live auto-scroll with pause/resume controls.
     - Severity dropdown filter and instant trace ID search.
     - "Zero-Trust PII Masked" security badge validating client-side credential safety.
  2. **Interactive 6-Hop Trace Waterfall**:
     - Visual horizontal waterfall bars depicting proportional latency across all 6 hops.
     - Automatic bottleneck badge alerting operators to upstream or inference delays.
  3. **What-If Trace Replay Simulator**:
     - One-click trigger to simulate historical traces against current edge rules.
     - Side-by-side outcome comparison card showing original vs replayed status codes, applied rules, and root-cause explanations.

---

## 5. Verification & Testing Evidence

1. **Automated Verification Script**:
   - `scripts/verify-stage-9-observability.sh` executes 20 automated checks across backend services, controllers, Helm manifests, Terraform resources, and frontend components with **100% pass rate (0 failures)**.
2. **Backend Unit & Integration Tests**:
   - `RealTimeLogStreamServiceTest`: Validates SSE subscription, ring-buffer replay, and PII masking.
   - `OtelTelemetryBridgeServiceTest`: Validates 10% head-sampling, 100% tail-sampling on 5xx and $\ge 500\text{ms}$ latency spikes, and OTLP formatting.
   - `TraceReplayServiceTest`: Validates 6-hop waterfall reconstruction, deterministic rule replay, and cross-tenant IDOR protection.
   - `ObservabilityStreamControllerTest`: Validates REST endpoints and SSE streaming headers.
3. **Frontend Vitest Suite**:
   - `TraceAndLogStudio.test.jsx`: Validates UI rendering, log streaming, waterfall hop visualization, and what-if replay execution.
