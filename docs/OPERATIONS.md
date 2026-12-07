# SmartLB-AI: Operations & SRE Runbook

## 1. Monitoring & Observability
SmartLB-AI features integrated distributed telemetry, multi-tier uptime monitoring, and SLA enforcement.

### Actuator Health Endpoints
- **Liveness Probe**: `GET /actuator/health/liveness` (Returns `UP` if process is functioning).
- **Readiness Probe**: `GET /actuator/health/readiness` (Returns `UP` if database connectivity and caches are ready).
- **Full Health**: `GET /actuator/health` (Authorized details).
- **Metrics**: `GET /actuator/metrics` (JVM memory, GC pauses, HTTP server requests).

### Phase 5.5 Observability API
- **Overview Metrics**: `GET /api/v1/analytics/overview` (Total requests, RPS, P95 latency, error budget remaining).
- **Traffic Analytics**: `GET /api/v1/analytics/traffic` (Status code distribution 2xx/3xx/4xx/5xx).
- **Performance & Percentiles**: `GET /api/v1/analytics/performance` ($P_{50}, P_{90}, P_{95}, P_{99}$ without percentile averaging).
- **Operational Timeline**: `GET /api/v1/operations/timeline` (Correlated anomalies, circuit breaker transitions, autoscaling actions).

---

## 2. Scaling Procedures

### Horizontal Autoscaling (HPA)
The backend cluster scales automatically from 2 to 10 replicas based on CPU (70% target) and memory utilization (80% target):
```bash
kubectl get hpa -n smartlb-system
```

Manual scaling override:
```bash
kubectl scale deployment/smartlb-backend --replicas=5 -n smartlb-system
```

---

## 3. Incident Response & Troubleshooting

### Scenario A: Unhealthy Backend Detected
1. Check backend pod logs:
   ```bash
   kubectl logs -n smartlb-system deployment/smartlb-backend --tail=100
   ```
2. Verify database connection pooling:
   - Check HikariCP connection timeout or active pool saturation in Actuator metrics.
3. Review Alert Center at `/alerts` in the dashboard to see deduplicated alert records and trigger self-healing recovery.

### Scenario B: Emergency Rollback
To immediately revert an errant deployment to the previous known-good revision:
```bash
./scripts/deploy/rollback.sh
```
Or manually via Kubernetes:
```bash
kubectl rollout undo deployment/smartlb-backend -n smartlb-system
```

