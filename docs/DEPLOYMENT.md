# SmartLB-AI: Production Deployment Architecture & Guide

## 1. Overview
SmartLB-AI is an enterprise-grade AI-Driven Multi-Tenant Load Balancer as a Service. This guide details production deployment patterns, container topology, environment configuration, and verification procedures.

---

## 2. Architecture & Service Topology

```
                  +----------------------------------------------+
                  |         Internet / Client Traffic            |
                  +----------------------------------------------+
                                         |
                                         v
                         +-------------------------------+
                         |   TLS Ingress / Reverse Proxy |
                         |       (Port 80 / 443)         |
                         +-------------------------------+
                                  |             |
           /proxy & /api/v1       |             |  All other paths
                                  v             v
       +-------------------------------+   +-----------------------------+
       |   SmartLB-AI Backend Cluster  |   |    Nginx Static Frontend    |
       |  (Spring Boot 4 / Java 21)    |   |     (React 19 / Vite SPA)   |
       |        Port: 8080             |   |          Port: 80           |
       +-------------------------------+   +-----------------------------+
                |               |
                v               v
    +-----------------------+   +------------------------------------+
    | Python ML Service     |   | PostgreSQL Database                |
    | (FastAPI / Scikit-ML) |   | (Neon PostgreSQL Pooler)           |
    | Port: 8000            |   | Port: 5432                         |
    +-----------------------+   +------------------------------------+
```

### Component Roles
1. **Control & Data Plane Backend**:
   - Reverse proxy engine with dynamic routing strategies (Round Robin, Weighted, Least Connections, Intelligent ML).
   - Real-time telemetry accumulator and Phase 5.5 distributed observability engine.
   - SLA compliance evaluation and operational alerting.
2. **React Management Frontend**:
   - Single-Page Application (SPA) served via Nginx with automated client-side routing fallback (`try_files $uri $uri/ /index.html`).
   - Security headers enforced at the web server layer.
3. **Python ML & Workload Prediction Service**:
   - Internal inference server running isolated on port 8000.
   - Non-root runtime with bounded concurrency (`--workers 2 --limit-concurrency 150`).
4. **Data Persistence**:
   - Neon PostgreSQL cloud pooler with TLS connection requirement (`sslmode=require`).

---

## 3. Deployment Models

### Model A: Docker Compose (Single Node / Staging / Edge)
Recommended for development environments, single-node cloud VMs (e.g. AWS EC2, DigitalOcean Droplet, GCP Compute Engine).

#### Commands:
```bash
# 1. Copy environment template and configure secrets
cp .env.example .env
# Edit .env with your real JWT_SECRET and PostgreSQL credentials

# 2. Build and launch production containers in detached mode
docker compose -f docker-compose.prod.yml up -d --build

# 3. Verify container health
docker compose -f docker-compose.prod.yml ps

# 4. View real-time logs
docker compose -f docker-compose.prod.yml logs -f backend
```

---

### Model B: Kubernetes (Enterprise Multi-Node Cluster)
Recommended for high-availability, multi-tenant cloud deployments with autoscaling and zero-downtime rolling updates.

#### Prerequisites:
- Kubernetes 1.28+
- Ingress-Nginx or cloud load balancer
- Cert-Manager for automated Let's Encrypt TLS

#### Commands:
```bash
# 1. Create dedicated namespace
kubectl apply -f k8s/namespace.yaml

# 2. Apply ConfigMap and Secret (ensure real secrets are configured)
kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/secret.yaml

# 3. Deploy ML Prediction Service
kubectl apply -f k8s/ml-service-deployment.yaml

# 4. Deploy Spring Boot Backend and Service
kubectl apply -f k8s/backend-deployment.yaml
kubectl apply -f k8s/backend-service.yaml

# 5. Deploy React Frontend Dashboard
kubectl apply -f k8s/frontend-deployment.yaml

# 6. Apply Ingress, HPA and Network Isolation Policies
kubectl apply -f k8s/ingress.yaml
kubectl apply -f k8s/hpa.yaml
kubectl apply -f k8s/network-policy.yaml

# 7. Check rollout status
kubectl rollout status deployment/smartlb-backend -n smartlb-system
```

---

## 4. Post-Deployment Verification
Execute the automated health and smoke verification suite:
```bash
./scripts/deploy/verify-deployment.sh
```

To run dry-run validation:
```bash
./scripts/deploy/verify-deployment.sh --dry-run
```

