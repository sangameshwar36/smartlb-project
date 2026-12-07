# SmartLB-AI: Security Hardening & Compliance Guide

## 1. Security Architecture Principles

### A. Non-Root Container Execution
All container images enforce dedicated non-root users:
- **Backend**: User `spring` (UID 10001)
- **Frontend**: Nginx worker running under `nginx` (UID 101)
- **ML Service**: User `mluser` (UID 10002)

### B. Secrets & Credential Protection
- `ProductionSecurityValidator` executes at Spring Boot startup. If `SPRING_PROFILES_ACTIVE=prod` and the default development JWT key or an empty database password is detected, startup is rejected with `IllegalStateException`.
- JWT secrets must be at least 256 bits (32 bytes) Base64-encoded.
- Never commit `.env` or plaintext credentials to version control.

### C. Network Policy & Least Privilege
- The Python ML inference service (`smartlb-ml-service`) is isolated from the public internet. Ingress is restricted via `NetworkPolicy` strictly to backend pods.
- Public ingress routes only to `/` (Frontend SPA), `/api/v1` (Management API), and `/proxy` (Customer website reverse proxy).
- Actuator endpoints (`/actuator/**`) are protected; only `/actuator/health` probes are permitted without authentication.

### D. Web Application Security Headers (Nginx)
The frontend proxy enforces:
- `X-Content-Type-Options: nosniff`
- `X-Frame-Options: SAMEORIGIN`
- `X-XSS-Protection: 1; mode=block`
- `Referrer-Policy: strict-origin-when-cross-origin`
- `Content-Security-Policy`: Restricts resource loads to trusted origins.

### E. Rate Limiting & Proxy Protection
- Maximum request body size bounded (`10MB`).
- Request timeout: 10,000ms.
- Connect timeout: 5,000ms.
- Circuit breaker trips to open after consecutive failures, shielding upstream servers.

