# SmartLB-AI: CI/CD Automation, GitOps & Zero-Downtime Deployment Architecture

This document provides the definitive, production-grade guide for continuous integration, automated delivery, declarative GitOps management, and zero-downtime rolling deployments across all components of **SmartLB-AI: AI-Driven Multi-Tenant Load Balancer as a Service**.

---

## Guide 1: CI/CD Architecture Overview & Pipeline Lifecycle

SmartLB-AI employs a unified, multi-tier software delivery engine orchestrating the full lifecycle of the platform—from developer pull request to multi-region cloud deployment.

```
       +-------------------------------------------------------------+
       |               Developer Pull Request / Commit               |
       +-------------------------------------------------------------+
                                      |
                                      v
       +-------------------------------------------------------------+
       |                      STAGE 1: CI PIPELINE                   |
       |  - Secret Detection (Gitleaks, unmasked credentials)        |
       |  - IaC & Helm Validation (Docker Compose config, Helm lint) |
       |  - Backend CI (Java 21 / Maven, Flyway, 516+ tests)         |
       |  - Frontend CI (Node 22 / Vite / Vitest 66 tests)           |
       |  - ML Engine CI (Python 3.12 / pytest / model pipeline)     |
       |  - Trivy Container & Dependency Vulnerability Scan          |
       +-------------------------------------------------------------+
                                      |
                               (On Merge / Tag)
                                      v
       +-------------------------------------------------------------+
       |                      STAGE 2: CD PIPELINE                   |
       |  - Immutable Container Image Build (Multi-stage Docker)     |
       |  - Dual Tagging: Semantic Release (vX.Y.Z) + Git Commit SHA |
       |  - Image Registry Push (ghcr.io / AWS ECR)                  |
       +-------------------------------------------------------------+
                                      |
                                      v
       +-------------------------------------------------------------+
       |                  STAGE 3: STAGING PROMOTION                 |
       |  - Argo CD / Helm Rollout to 'smartlb-staging'              |
       |  - Zero-Downtime Rolling Update (maxSurge=1, maxUnavail=0)  |
       |  - Automated Smoke & Canary Health Verification             |
       +-------------------------------------------------------------+
                                      |
                           (Manual Approval Gate)
                                      v
       +-------------------------------------------------------------+
       |                 STAGE 4: PRODUCTION ROLLOUT                 |
       |  - Argo CD / Helm Release to 'smartlb-prod'                 |
       |  - Pre-flight Secret & Infrastructure Validation            |
       |  - Zero-Downtime Pod Replacement with 30s Graceful Drain    |
       |  - Live Health Probes (Startup -> Liveness -> Readiness)    |
       |  - Post-Deployment Smoke Verification                       |
       |  - If Failure: Automatic Instant Rollback (rollback.sh)     |
       +-------------------------------------------------------------+
```

---

## Guide 2: Continuous Integration & Multi-Module Verification Matrix

The CI workflow (`.github/workflows/ci.yml`) executes parallel validation across all platform modules on every pull request and push to `main` or `develop`:

| Pipeline Job | Runtime & Tools | Verification Scope | Gate Failure Policy |
|---|---|---|---|
| `security-and-lint` | Gitleaks, Docker, Helm v3 | Scans commits for secrets, validates compose specs, executes `helm lint` on chart & prod values | Blocks downstream jobs immediately |
| `backend-test` | Temurin OpenJDK 21, Maven 3.9 | Compiles Java code, runs 516 unit/integration tests (`SPRING_PROFILES_ACTIVE=test`), verifies Flyway DDL | Hard fail; Surefire reports archived for 7 days |
| `frontend-test` | Node.js 22, npm, Vitest, Vite | Runs `npm ci`, executes 66 Vitest unit tests, compiles production bundle via Vite (`dist/`) | Hard fail; `dist/` bundle archived for 7 days |
| `ml-service-test` | Python 3.12, pip, pytest | Pre-warms ML artifact pipeline, executes workload forecasting & anomaly detection test suites | Hard fail |
| `container-scan` | Docker Buildx, Trivy | Builds runtime images, scans for CRITICAL/HIGH CVEs in OS base packages and runtime dependencies | Blocks publication if critical unfixed CVEs exist |

---

## Guide 3: Automated Security Scanning & Compliance Gates

1. **Gitleaks Secret Detection:**
   - Pre-commit and CI hooks scan for unmasked RSA/SSH private keys, cloud tokens (`AKIA...`), and plain password assignments (`password: npg_...`).
   - `.env.example` and documentation files are strictly scoped to sanitized placeholders.
2. **Infrastructure as Code (IaC) Linting:**
   - Docker Compose syntax is validated using `docker compose config`.
   - Helm chart formatting, values schemas, and Kubernetes API compatibility are validated using `helm lint helm/smartlb-ai --values helm/smartlb-ai/values-prod.yaml`.
3. **Container Vulnerability Scanning (Trivy):**
   - Scans final runtime container layers against the National Vulnerability Database (NVD).
   - Only minimal runtime bases are used (`eclipse-temurin:21-jre-jammy`, `nginx:1.27-alpine`, `python:3.12-slim`).

---

## Guide 4: Container Image Lifecycle, Multi-Arch Builds & Immutable SHA Tagging

1. **Multi-Stage Build Isolation:**
   - **Backend:** Stage 1 uses `eclipse-temurin:21-jdk-jammy` with Maven layer caching (`mvnw dependency:go-offline`). Stage 2 copies only the final `app.jar` into `eclipse-temurin:21-jre-jammy`.
   - **Frontend:** Stage 1 uses `node:22-alpine` to execute `npm run build`. Stage 2 copies `dist/` into `nginx:1.27-alpine`.
   - **ML Service:** Uses `python:3.12-slim`, pre-calculates model weights via `python -m src.pipeline`, and sets up Uvicorn.
2. **Immutable Release Tagging:**
   - Every published image is tagged with its Git commit SHA (`${{ steps.meta.outputs.tag }}`) and release version tag (`v1.0.0-7f3a8b2`).
   - Tags like `latest` are maintained solely as pointers and are never relied upon for production Kubernetes deployments.
3. **Dedicated Non-Root User Execution:**
   - Backend runs as `USER spring:spring` (UID 10001, GID 10001).
   - Frontend runs as `USER nginx` (UID 101, GID 101).
   - ML service runs as `USER mluser:mlgroup` (UID 10002, GID 10002).

---

## Guide 5: GitOps Architecture with Argo CD & Declarative State

SmartLB-AI manages cluster state declaratively via Argo CD Application custom resources located in `gitops/argocd/`:

1. **Staging Application (`gitops/argocd/application-staging.yaml`):**
   - Target Revision: `develop`
   - Destination Namespace: `smartlb-staging`
   - Synchronization: Automated with `prune: true` and `selfHeal: true`. Any manual drift introduced to the cluster is automatically reconciled back to the Git source of truth.
2. **Production Application (`gitops/argocd/application-production.yaml`):**
   - Target Revision: `main`
   - Destination Namespace: `smartlb-prod`
   - Synchronization: Configured with `RespectIgnoreDifferences=true` on `/spec/replicas` so that the Kubernetes Horizontal Pod Autoscaler (HPA) dynamically scales pods between 3 and 12 replicas without triggering GitOps drift warnings.
   - Sync Retries: 3 attempts with exponential backoff (10s base, max 5m).

---

## Guide 6: Multi-Environment Promotion Strategy (Dev $\to$ Staging $\to$ Prod)

```
[Developer Branch]
       │
       ▼ (Pull Request + CI Passing)
[develop Branch] ──▶ Auto-deploy to 'smartlb-staging'
       │
       ▼ (Automated Smoke Verification: verify-deployment.sh)
[Release Tag Created: v*.*.*]
       │
       ▼ (Manual Review & Approval in GitHub Environment Gate)
[main Branch] ──▶ Zero-Downtime Deployment to 'smartlb-prod'
```

1. **Promotion Gates:**
   - Promotion to `production` requires passing all Staging integration smoke tests and an explicit review from an authorized release engineer.
2. **Environment Configuration Parity:**
   - Both environments share identical Helm charts (`helm/smartlb-ai`).
   - Environmental variance is isolated strictly to overlay values:
     - Staging: `gitops/environments/staging/values.yaml` (2 replicas, single AZ permitted, debugging enabled).
     - Production: `gitops/environments/production/values.yaml` and `helm/smartlb-ai/values-prod.yaml` (minimum 3 replicas across multiple AZs, HPA enabled, Pod Disruption Budgets active, strict TLS 1.3).

---

## Guide 7: Zero-Downtime Deployment Architecture & Rolling Update Mechanics

To guarantee zero dropped requests during software updates, all deployment manifests (`backend-deployment.yaml`, `frontend-deployment.yaml`, `ml-service-deployment.yaml`) enforce:

```yaml
spec:
  replicas: 3
  strategy:
    type: RollingUpdate
    rollingUpdate:
      maxSurge: 1       # Kubernetes spins up 1 new pod before touching old pods
      maxUnavailable: 0 # Zero pods can be offline during the update
```

**Step-by-step rollout execution:**
1. A new replica with the target image tag is scheduled on an available cluster node.
2. The pod enters the container creation and startup phase.
3. The `startupProbe` polls `/actuator/health/liveness` every 5 seconds until Spring Boot finishes application context bootstrap.
4. Once the startup probe succeeds, the `readinessProbe` polls `/actuator/health/readiness`.
5. Only after the readiness probe returns HTTP 200 does the AWS Load Balancer Controller add the new pod IP to target groups.
6. Kubernetes then issues a `SIGTERM` signal to one old pod, beginning the graceful shutdown drain.
7. This sequence repeats until 100% of the replicas run the new image version.

---

## Guide 8: Graceful Shutdown & Connection Draining Lifecycle

1. **Termination Grace Period:**
   - All deployments declare `terminationGracePeriodSeconds: 30`.
2. **Spring Boot Graceful Shutdown (`application.yml`):**
   ```yaml
   server:
     shutdown: graceful
   spring:
     lifecycle:
       timeout-per-shutdown-phase: 20s
   ```
3. **Execution Sequence:**
   - Pod is removed from endpoint routing: No new ingress HTTP requests are directed to this pod.
   - Active in-flight reverse proxy connections are given up to 20 seconds to conclude cleanly.
   - Long-running database transactions commit or roll back safely.
   - Connection pools (HikariCP) close active sockets.
   - JVM exits with code 0 before the 30-second deadline expires.

---

## Guide 9: Pod Disruption Budgets & High Availability Guarantees

Pod Disruption Budgets (`helm/smartlb-ai/templates/pdb.yaml`) ensure that cluster maintenance operations (e.g. node drain, AMI upgrades, autoscaling scale-in) never reduce active pods below safe operational capacity:

```yaml
apiVersion: policy/v1
kind: PodDisruptionBudget
metadata:
  name: smartlb-ai-backend-pdb
spec:
  minAvailable: 2
  selector:
    matchLabels:
      app.kubernetes.io/component: backend
```

- Even during unexpected node evictions or scheduled Kubernetes maintenance, at least 2 backend pods and 2 frontend pods remain online simultaneously to handle production traffic.

---

## Guide 10: Automated Post-Deployment Verification & Smoke Testing

The verification script (`scripts/deploy/verify-deployment.sh`) executes automated synthetic health checks immediately following a deployment:

1. **Actuator Health & Readiness:** Validates `/actuator/health` and `/actuator/health/readiness` respond HTTP 200 within 5 seconds.
2. **Database Connectivity:** Validates HikariCP pool has established live pooled connections.
3. **ML Service Reachability:** Verifies `/health` on port 8000 returns `{"status":"ok","model_version":"1.0.0"}`.
4. **Frontend Asset Delivery:** Queries `/healthz` on the Nginx frontend pod to ensure HTML and static JavaScript chunks are servable.
5. **Reverse Proxy Pass-Through:** Performs a synthetic HTTP dispatch through the reverse proxy route `/proxy/test` to verify load balancer forwarding rules.

---

## Guide 11: Automated Rollback Mechanics & Failure Remediation

If any health check fails during deployment or post-verification, the pipeline triggers an immediate automated rollback via `scripts/deploy/rollback.sh`:

1. **Kubernetes Rollout Undo:**
   ```bash
   kubectl rollout undo deployment/smartlb-backend -n smartlb-prod
   kubectl rollout undo deployment/smartlb-frontend -n smartlb-prod
   kubectl rollout undo deployment/smartlb-ml-service -n smartlb-prod
   ```
2. **Docker Compose Rollback:**
   ```bash
   export IMAGE_TAG="${PREVIOUS_KNOWN_GOOD_TAG}"
   docker compose -f docker-compose.prod.yml up -d --remove-orphans
   ```
3. **Idempotency:**
   - Can be safely run multiple times without causing split-brain states or destructive side effects.
   - Tested and verified in dry-run mode (`scripts/deploy/rollback.sh --dry-run`).

---

## Guide 12: Database Migration Safety & Expand-Contract Schema Evolution

To enable zero-downtime rolling updates where both old and new application instances query the database simultaneously during a 10-minute rollout window, all Flyway migrations adhere to the **Expand-and-Contract (Parallel Run)** pattern:

1. **Expand Phase (Non-destructive Additions):**
   - New tables, nullable columns, and indexes are added (`CREATE TABLE IF NOT EXISTS`, `ADD COLUMN IF NOT EXISTS`).
   - Existing columns are NEVER renamed or dropped in the same release that introduces their replacements.
2. **Parallel Run Phase:**
   - Both pod versions run concurrently. New code writes to both old and new columns if necessary, or reads from fallback paths.
3. **Contract Phase (Deferred Cleanup):**
   - Deprecated columns and legacy indexes are dropped only in a subsequent release after all running pods have transitioned to the new schema.
4. **Verification:**
   - Validated automatically in `CiCdAndDeploymentAutomationIntegrationTest.testDatabaseMigrationSafetyExpandContract()`.

---

## Guide 13: SRE Runbook: Continuous Delivery Operations & Emergency Incident Procedures

### Procedure 1: Triggering an Emergency Production Hotfix Rollout
```bash
# 1. Create hotfix branch and commit patch
git checkout -b hotfix/v1.0.1
git commit -m "fix(proxy): resolve connection leak"

# 2. Tag semantic hotfix release
git tag -a v1.0.1 -m "Production Hotfix Release v1.0.1"
git push origin v1.0.1

# 3. CD pipeline builds, scans, promotes to staging, and requests production approval.
```

### Procedure 2: Manual Rollback Intervention
If an issue escapes automated detection and requires immediate human rollback:
```bash
# Execute emergency rollback script directly
bash scripts/deploy/rollback.sh

# Await confirmation of rollout restoration
kubectl rollout status deployment/smartlb-backend -n smartlb-prod
```

### Procedure 3: Forcing an Argo CD Hard Sync
```bash
argocd app sync smartlb-ai-production --force --prune
argocd app wait smartlb-ai-production --health
```

---

## Verification & Test Status Summary
- **Backend Tests:** 516 / 516 passing (100%)
- **Frontend Tests:** 66 / 66 passing (100%)
- **CI/CD Integration Suite:** 8 / 8 passing (100%)
- **Production Zero Downtime:** Enforced via `maxSurge: 1`, `maxUnavailable: 0`, readiness probes, and 30s graceful connection draining.

