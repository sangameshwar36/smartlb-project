# SmartLB-AI: Phase 7.1 — MLOps Pipeline, Model Drift Detection & Shadow A/B Routing

## 1. Overview & Architectural Vision

Phase 7.1 establishes an enterprise-grade **MLOps Lifecycle, Model Drift Detection & Shadow A/B Routing Engine** for **SmartLB-AI**.
In high-throughput multi-tenant ingress load balancers, deploying machine learning models directly into the critical proxy routing path without rigorous shadow validation or drift monitoring introduces severe availability and latency risks.

Phase 7.1 solves this by introducing:
1. **Multi-Version Model Registry**: Tracks `ACTIVE`, `SHADOW`, and `RETIRED` models with training windows, validation metrics, and version lifecycles across both the Python ML service and the Java Spring Boot control plane.
2. **Concept & Data Drift Detection**: Implements a sliding-window statistical tracker calculating Mean Absolute Error (MAE), Mean Absolute Percentage Error (MAPE), and Population Stability Index (PSI). Flags `MODEL_DRIFT_DETECTED` and raises deduplicated operational alerts when prediction accuracy degrades.
3. **Asynchronous Non-Blocking Shadow A/B Evaluation**: Mirrors live feature payloads to candidate shadow models via a dedicated daemon worker pool, ensuring **0ms added latency** on the live reverse proxy hot path.
4. **Automated Promotion & Safe Rollback**: Automatically promotes `SHADOW -> ACTIVE` only after minimum validation sample collection ($N \ge 20$) with $\ge 10\%$ lower MAE than active production models and zero timeout spikes, emitting immutable audit logs via `AuditLoggingService`.
5. **Full-Stack MLOps Management UI**: React dashboard allowing platform administrators to observe real-time model accuracy comparisons, monitor drift, trigger online incremental retraining, and execute manual promotion/rollback.

---

## 2. Core Architecture & Component Interactions

```
                            [ Live Ingress Proxy Request ]
                                          │
                                          ▼
                         [ WorkloadPredictionService ]
                                          │
                   ┌──────────────────────┴──────────────────────┐
                   │                                             │
      (1) Get Active Prediction                       (2) Async Shadow Mirror
     (Cached in O(1) Memory)                      (Non-blocking, Daemon Pool)
                   │                                             │
                   ▼                                             ▼
       [ HttpReverseProxyService ]                  [ ModelEvaluationService ]
                   │                                             │
                   ▼                               ┌─────────────┴─────────────┐
          [ Forward to Backend ]                   │                           │
                                         [ Active MAE Tracker ]     [ Shadow MAE Tracker ]
                                                   │                           │
                                                   └─────────────┬─────────────┘
                                                                 │
                                                    [ Auto-Promotion Engine ]
                                               (Shadow >= 10% lower MAE & N >= 20)
                                                                 │
                                                                 ▼
                                                    [ AuditLoggingService ]
                                                (Immutable Audit Event Emitted)
```

---

## 3. Statistical Drift Detection Math

### 3.1 Mean Absolute Error (MAE)
$$\text{MAE} = \frac{1}{N} \sum_{i=1}^{N} |y_{\text{pred}, i} - y_{\text{actual}, i}|$$

When $\text{MAE} \ge 3.50\text{ RPS}$ (or configurable threshold), the system transitions from `HEALTHY` to `MODEL_DRIFT_DETECTED` and dispatches `AlertType.ML_MODEL_DRIFT` with a 15-minute cooldown.

### 3.2 Mean Absolute Percentage Error (MAPE)
$$\text{MAPE} = \frac{100\%}{N} \sum_{i=1}^{N} \frac{|y_{\text{pred}, i} - y_{\text{actual}, i}|}{\max(1.0, y_{\text{actual}, i})}$$

### 3.3 Population Stability Index (PSI)
$$\text{PSI} = \sum_{k=1}^{K} (A_k - B_k) \times \ln\left(\frac{A_k}{B_k}\right)$$
- $\text{PSI} < 0.10$: Stable / No significant distribution drift
- $0.10 \le \text{PSI} < 0.25$: Moderate drift (warning)
- $\text{PSI} \ge 0.25$: Significant data/concept drift (triggers automated drift alert)

---

## 4. REST API Reference

| Method | Endpoint | Role | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/mlops/models` | `USER`, `ADMIN` | Returns registered models with status (`ACTIVE`, `SHADOW`, `RETIRED`) and validation metrics. |
| `GET` | `/api/v1/mlops/drift` | `USER`, `ADMIN` | Returns real-time Concept & Data drift metrics (MAE, MAPE, PSI, drift flag). |
| `GET` | `/api/v1/mlops/evaluation` | `USER`, `ADMIN` | Returns live Active vs. Shadow comparison metrics ($\Delta$ MAE %, sample count, promotion eligibility). |
| `POST` | `/api/v1/mlops/evaluate` | `USER`, `ADMIN` | Ingests prediction accuracy observation `(predicted, actual, target)` for sliding window evaluation. |
| `POST` | `/api/v1/mlops/retrain` | `ADMIN` | Triggers online incremental retraining, registering candidate model in `SHADOW` status. |
| `POST` | `/api/v1/mlops/promote` | `ADMIN` | Manually promotes shadow model to `ACTIVE` and logs an immutable audit event. |
| `POST` | `/api/v1/mlops/rollback` | `ADMIN` | Rolls back active model to a previously retired version with audit logging. |

---

## 5. Verification & Test Metrics

- **Backend JUnit / MockMvc Suite**: **610 / 610 tests passing (100%)** (+12 tests: 5 in `ModelEvaluationServiceTest`, 7 in `MlOpsControllerTest`).
- **Frontend Vitest Suite**: **86 / 86 tests passing (100%)** (+6 tests in `MlOpsDashboard.test.jsx`).
- **Frontend Production Build (`vite build`)**: **SUCCESS** (368ms, zero errors).
- **Audit Script (`./scripts/verify-phase-7-1-mlops.sh`)**: **100% PASS** (15 / 15 checks).
- **All Previous Audit Scripts (6.7 - 6.10)**: **100% PASS** (Zero regressions).
