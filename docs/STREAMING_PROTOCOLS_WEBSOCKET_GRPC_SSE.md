# SmartLB-AI: WebSockets, gRPC / HTTP/2 Multiplexing & Server-Sent Events (SSE) Streaming Proxy (Phase 7.3)

## 1. Executive Architecture Overview

In **SmartLB-AI Phase 7.3**, the reverse proxy ingress data plane is extended with native real-time and multiplexed streaming protocol handlers:
- **Server-Sent Events (SSE)**: Zero-buffering reactive token-by-token streaming with continuous flushing and client disconnect propagation.
- **WebSockets (RFC 6455)**: Bidirectional full-duplex frame relay with consistent sticky backend affinity (`IP_HASH` session pinning).
- **gRPC / HTTP/2**: Multiplexed stream proxying preserving gRPC metadata, deadline timeouts (`grpc-timeout`), and response trailers (`grpc-status`, `grpc-message`).

```
                              [ Incoming Client Request ]
                                           │
                                           ▼
                                 [ Host / Domain Resolution ]
                                           │
                                           ▼
                                [ L7 Edge Rules & WAFv2 ]
                                           │
                                           ▼
                          [ Protocol Detection & Classification ]
                                           │
             ┌─────────────────────────────┼─────────────────────────────┐
             ▼                             ▼                             ▼
       [ WebSockets ]                    [ SSE ]                   [ gRPC / HTTP/2 ]
   Upgrade: websocket             Accept: text/event-stream      Content-Type: application/grpc
             │                             │                             │
    Sticky Session Pinning        Zero-Buffering Flush         HTTP/2 Multiplexing
    (IP_HASH / Affinity)          Continuous Stream Push        Trailers Preservation
             │                             │                             │
             └─────────────────────────────┼─────────────────────────────┘
                                           │
                                           ▼
                             [ Upstream Backend Servers ]
                          (Active Stream Load Tracking)
```

---

## 2. Protocol Capabilities & Execution Details

### 2.1 Server-Sent Events (SSE)
- **Header triggers**: `Accept: text/event-stream` or response `Content-Type: text/event-stream`.
- **Response Headers**:
  - `Content-Type: text/event-stream; charset=UTF-8`
  - `Cache-Control: no-cache, no-transform`
  - `Connection: keep-alive`
  - `X-Accel-Buffering: no`
- **Zero-buffering pipeline**: Small chunk read buffers (512 bytes) with immediate `OutputStream.flush()` after every chunk to prevent buffering delays on AI token generation (e.g. LLM inference responses).
- **Client disconnect detection**: Detects client socket terminations and aborts upstream stream without resource leaking.

### 2.2 WebSockets (RFC 6455)
- **Handshake Validation**: Validates `Upgrade: websocket`, `Connection: Upgrade`, and `Sec-WebSocket-Key`.
- **Sticky Backend Affinity**: Uses `selectStickyWebSocketBackend` (`IP_HASH` or session pinning) to ensure client connections remain pinned to the same backend node throughout the session.
- **Full-Duplex Relay**: Relays text frames, binary frames, ping/pong frames, and close frames bidirectionally using dedicated asynchronous stream transfer threads.
- **SSRF & Security Gating**: Enforces `TargetSecurityValidator` and `EdgeRuleService` prior to the 101 Switching Protocols upgrade handshake.

### 2.3 gRPC / HTTP/2 Multiplexing
- **Header triggers**: `Content-Type: application/grpc` or `application/grpc+*`.
- **HTTP/2 Transport**: Upstream communication uses JDK `HttpClient` in `HTTP_2` mode.
- **Trailers Preservation**: Forwards standard gRPC response trailers (`grpc-status`, `grpc-message`, `grpc-status-details-bin`) and request deadline headers (`grpc-timeout`).

---

## 3. Streaming Connection State Tracking

`BackendRuntimeState` and `BackendStateTracker` maintain dedicated atomic counters for active streaming connections:
- `activeWebSocketConnections`
- `activeSseStreams`
- `activeGrpcStreams`

The `LeastConnectionsStrategyHandler` evaluates total active requests:
$$\text{effectiveLoad} = \text{activeRequests} + \text{activeWebSockets} + \text{activeSse} + \text{activeGrpc}$$
This ensures that long-lived streaming connections are factored into load-balancing decisions and pod draining operations.

---

## 4. Telemetry & Micrometer Metrics

The `LoadBalancerMetricsService` exports real-time Prometheus gauges:
- `smartlb.streaming.active.websockets`: Number of active WebSocket tunnels.
- `smartlb.streaming.active.sse`: Number of active SSE streams.
- `smartlb.streaming.active.grpc`: Number of active gRPC streams.
- Upstream and downstream byte counters for total stream throughput.
- Protocol upgrade rejection counters when a tenant disables specific protocols.

---

## 5. Control Plane REST API

All endpoints are scoped under `/api/v1/tenants/{tenantId}/websites/{websiteId}/protocols` with RBAC security:

| Method | Endpoint | RBAC Roles | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/stats` | `CUSTOMER`, `ADMIN` | Fetches active streaming connection counts, bandwidth, and per-backend breakdown. |
| `GET` | `/config` | `CUSTOMER`, `ADMIN` | Retrieves per-website protocol toggles and stream limits. |
| `PUT` | `/config` | `CUSTOMER`, `ADMIN` | Updates protocol toggles (`allowWebSockets`, `allowSseStreaming`, `allowGrpcHttp2`) and idle timeouts. |

---

## 6. Frontend Streaming Protocols Studio (`/protocols`)

The React UI provides:
- **Real-Time Telemetry Cards**: Active WebSocket tunnels, active SSE streams, gRPC streams, and total upstream/downstream bandwidth.
- **Policy Configuration**: Interactive toggles for WebSockets, SSE, and gRPC with configurable idle timeout and stream limits.
- **Interactive Stream Connection Probe**: Diagnostic console allowing operators to execute synthetic WebSocket or SSE connection probes against target paths.
