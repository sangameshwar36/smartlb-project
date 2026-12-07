# Phase 6.7: Production Security Hardening, Secrets Management & Supply Chain Security

## Executive Summary

SmartLB-AI employs a defense-in-depth, zero-trust security architecture across the physical, edge, network, container, application, and supply chain operational layers. This document details the cryptographic safeguards, automated secret lifecycles, admission controls, threat model, compliance posture, and operational runbooks governing production deployments.

---

## 1. STRIDE Threat Model

| STRIDE Category | Threat Description | Affected Component | Implemented Mitigation & Safeguards | Test / Verification Evidence |
|---|---|---|---|---|
| **Spoofing (S)** | Forged JWT authentication tokens or forged API keys attempting impersonation. | `JwtTokenProvider`, `ApiKeyAuthenticationFilter` | Dual-key HMAC-SHA256 signature verification (minimum 256 bits), SHA-256 API key hashing with unique prefix lookup, strict rejection of default dev secrets at startup. | `JwtKeyRotationAndSecurityValidationTest`, `ProductionSecurityValidatorTest` |
| **Tampering (T)** | Modification of container images, deployment manifests, or DNS targets in transit. | CI/CD Pipelines, Registry, Ingress | Sigstore Cosign keyless container signing with GitHub Actions OIDC identity; Kyverno admission policy enforcing signature verification before pod scheduling; DNS validation. | `kyverno-image-signature-policy.yaml`, `.github/workflows/cd.yml` |
| **Repudiation (R)** | Malicious administrative or customer actions taken without attributable audit logging. | Platform Management API, Audit Engine | Immutable AWS CloudTrail multi-region audit trails with KMS envelope encryption and digest log validation; `AuditLoggingService` writing to PostgreSQL with strict actor indexing. | `compliance.tf`, `AuditLoggingServiceTest` |
| **Information Disclosure (I)** | Leaked database passwords, secrets in source control, or cloud metadata extraction via SSRF. | Application Config, Reverse Proxy, IMDS | Credential sanitization (zero default passwords in configs/compose); Gitleaks pre-commit & CI scanning; `TargetSecurityValidator` unconditionally blocking link-local/metadata IPs, decimal DWORDs, hex/octal representations, and IPv6-mapped IPv4. | `TargetSecurityValidatorTest`, `.gitleaks.toml`, `verify-phase-6-7-security.sh` |
| **Denial of Service (D)** | Volumetric L7 HTTP floods, algorithmic slowloris, or unbounded resource consumption. | AWS ALB, Ingress, Pods | AWS WAFv2 regional WebACL with rate-limiting (2,000 requests / 5 min per IP), AWS Managed Core & Bad Input rules; Kubernetes `ResourceQuota`, `LimitRange`, and `PodDisruptionBudget`. | `modules/waf/main.tf`, `resourcequota.yaml`, `limitrange.yaml` |
| **Elevation of Privilege (E)** | Insecure Direct Object References (IDOR) or container breakout to host root. | `TenantAccessValidator`, Kubernetes Pods | Strict hierarchical tenant validation (`TenantAccessValidator` validating tenant -> website -> backend server); Pod Security Standard "Restricted" (`runAsNonRoot: true`, `readOnlyRootFilesystem: true`, `drop: ["ALL"]`, `seccompProfile: RuntimeDefault`). | `TenantIsolationAndIdorSecurityTest`, `backend-deployment.yaml`, `frontend-deployment.yaml` |

---

## 2. Secrets Management & Dual-Key JWT Rotation

### 2.1 Architecture & IRSA Integration

SmartLB-AI strictly forbids plaintext secrets in code, container images, Helm values files, or Docker Compose manifests. Secrets are managed centrally via **AWS Secrets Manager** and synchronized into Kubernetes namespaces using the **External Secrets Operator (ESO)** backed by **IAM Roles for Service Accounts (IRSA)**:

```
[ AWS Secrets Manager ]
       │
       │ IRSA (smartlb-backend-sa via OIDC)
       ▼
[ External Secrets Operator (SecretStore) ]
       │
       ▼
[ Kubernetes Secret: smartlb-production-secrets ]
       │
       ▼
[ SmartLB Pod Environment Variables ]
```

### 2.2 Dual-Key JWT Rotation Runbook

To achieve zero-downtime key rotation without invalidating active customer sessions or requiring coordinated mass re-logins, `JwtTokenProvider` supports a dual-key verification model:

1. **`app.jwt.secret` (`JWT_SECRET`)**: The active primary key used for minting and signing all new JWT tokens.
2. **`app.jwt.previous-secret` (`JWT_PREVIOUS_SECRET`)**: The secondary fallback key used exclusively for validating legacy tokens issued prior to rotation.

#### Step-by-Step Key Rotation Procedure:

```bash
# Step 1: Generate a cryptographically secure 256-bit (32-byte) Base64 secret
NEW_KEY=$(openssl rand -base64 32)
echo "Generated New Secret: ${NEW_KEY}"

# Step 2: Retrieve the currently deployed active secret (Key A)
CURRENT_KEY=$(aws secretsmanager get-secret-value --secret-id smartlb/prod/jwt-secret --query SecretString --output text)

# Step 3: Update AWS Secrets Manager with dual-key rotation values
# Put NEW_KEY as primary and CURRENT_KEY as previous-secret
aws secretsmanager update-secret --secret-id smartlb/prod/jwt-secret --secret-string "${NEW_KEY}"
aws secretsmanager update-secret --secret-id smartlb/prod/jwt-previous-secret --secret-string "${CURRENT_KEY}"

# Step 4: External Secrets Operator automatically syncs the updated secrets within refreshInterval (1h)
# Or force immediate synchronization:
kubectl annotate externalsecret smartlb-ai-external-secrets -n smartlb-system force-sync=$(date +%s) --overwrite

# Step 5: Perform rolling restart of backend pods
kubectl rollout restart deployment/smartlb-backend -n smartlb-system
kubectl rollout status deployment/smartlb-backend -n smartlb-system

# Step 6: Wait for active token expiration window (e.g., 24 hours / JWT_EXPIRATION_MS)
# During this window:
# - New logins receive tokens signed with NEW_KEY
# - Existing active tokens signed with CURRENT_KEY continue to pass validation seamlessly

# Step 7: Decommission the previous secret after the grace window
aws secretsmanager update-secret --secret-id smartlb/prod/jwt-previous-secret --secret-string ""
kubectl rollout restart deployment/smartlb-backend -n smartlb-system
```

---

## 3. Kubernetes Zero-Trust Network & Pod Security

### 3.1 Network Segmentation (Zero-Trust)

SmartLB-AI configures strict default-deny ingress and egress policies in `helm/smartlb-ai/templates/networkpolicy.yaml`:

- **Default Deny All:** Drops all unsolicited inbound and outbound network traffic across the namespace.
- **DNS Egress:** Explicitly allows UDP and TCP port 53 traffic targeted only at `kube-dns`.
- **Frontend Workloads:**
  - Ingress: Port 80 from AWS ALB Ingress Controller.
  - Egress: Port 8080 directed exclusively at Backend pods.
- **Backend Workloads:**
  - Ingress: Port 8080 from Ingress and Frontend.
  - Egress:
    - Port 8000 to internal ML prediction service pods.
    - Port 5432 to PostgreSQL database instances.
    - Port 6379 to Redis distributed state cache.
    - Ports 80, 443, 8080 to external customer servers with **explicit exclusion of link-local/cloud metadata subnets (`169.254.0.0/16`)**.
- **ML Service Workloads:**
  - Ingress: Port 8000 strictly restricted to Backend pods.
  - Egress: None (fully air-gapped).

### 3.2 Pod Security Standards ("Restricted")

All containerized application workloads adhere to the highest Kubernetes Pod Security Standard ("Restricted"):

```yaml
securityContext:
  runAsNonRoot: true
  runAsUser: 10001
  runAsGroup: 10001
  fsGroup: 10001
  seccompProfile:
    type: RuntimeDefault
containers:
  - name: backend
    securityContext:
      readOnlyRootFilesystem: true
      allowPrivilegeEscalation: false
      capabilities:
        drop:
          - ALL
    volumeMounts:
      - name: tmp-volume
        mountPath: /tmp
```

- **Graceful Termination Reconciliation:**
  - Kubernetes `terminationGracePeriodSeconds: 30`
  - Spring Boot `spring.lifecycle.timeout-per-shutdown-phase: 20s`
  - Provides a 10-second safety cushion for draining active proxy and API requests before SIGKILL is dispatched.

---

## 4. Edge & Application Security Hardening

### 4.1 AWS WAFv2 WebACL (Terraform Module)

Provisioned in `infra/terraform/modules/waf/main.tf` and wired into production ALBs:

1. **IP Rate Limiting:** Blocks any IP generating more than 2,000 requests per 5-minute evaluation window.
2. **AWSManagedRulesCommonRuleSet:** Defends against OWASP Top 10 web application vulnerabilities (SQLi, XSS, RCE).
3. **AWSManagedRulesKnownBadInputsRuleSet:** Rejects malicious request payloads, deserialization attacks, and shellshock exploits.
4. **AWSManagedRulesAmazonIpReputationList:** Shuts out Tor exit nodes, botnets, and known abusive IP ranges.

### 4.2 Security Headers (Ingress & Nginx)

Every HTTP response returned by SmartLB-AI edge nodes includes mandatory security headers:

- `Strict-Transport-Security: max-age=31536000; includeSubDomains; preload`
- `X-Content-Type-Options: nosniff`
- `X-Frame-Options: SAMEORIGIN` (or `DENY`)
- `Referrer-Policy: strict-origin-when-cross-origin`
- `Content-Security-Policy: default-src 'self'; script-src 'self' 'unsafe-inline'; ...`

### 4.3 Advanced SSRF Protection (`TargetSecurityValidator`)

`TargetSecurityValidator` enforces multi-layer input sanitization and address resolution guards:

- **Metadata IP Blocklist:** Unconditionally blocks `169.254.169.254`, `169.254.170.2`, `metadata.google.internal`, `100.100.100.200`, `fd00:ec2::254`, and `metadata.azure.com`.
- **Decimal DWORD Decoding:** Decodes decimal IP formats (e.g. `2852039166` -> `169.254.169.254`) and blocks them.
- **Hex & Octal Dotted Decoding:** Normalizes formats such as `0xa9.0xfe.0xa9.0xfe` and `0251.0376.0251.0376` before validation.
- **IPv6-Mapped IPv4:** Detects `::ffff:169.254.169.254` and `[::ffff:127.0.0.1]` representations and extracts embedded IPv4 addresses for inspection.
- **DNS Rebinding Prevention:** Inspects all resolved IP addresses (`getAllByName`); if any resolved target matches a private or link-local subnet, the entire target is rejected.

### 4.4 Tenant Isolation & IDOR Mitigation (`TenantAccessValidator`)

- Strict object graph validation prevents cross-tenant data traversal.
- Customers can only query or mutate websites, backends, certificates, and metrics that map to their validated `tenantId`.
- Any cross-tenant attempt throws `AccessDeniedException` and records a security incident in `SecurityMonitoringService`.

---

## 5. Software Supply Chain Security

### 5.1 CycloneDX Software Bill of Materials (SBOM)

- Automated generation of machine-readable CycloneDX SBOMs during backend Maven builds (`cyclonedx-maven-plugin`) and frontend npm builds.
- Uploaded as persistent artifacts with 14-day retention for vulnerability auditing and license compliance.

### 5.2 Cosign Keyless Image Signing (Sigstore)

- Container images built in GitHub Actions (`.github/workflows/cd.yml`) are cryptographically signed using **Sigstore Cosign** leveraging ephemeral OIDC credentials issued by GitHub (`id-token: write`).
- Signatures and SLSA Level 3 provenance attestations are pushed directly into the container registry alongside image manifests.

### 5.3 Kyverno Admission Control Enforcement

- `k8s/kyverno-image-signature-policy.yaml` defines a cluster policy requiring all container images running in `smartlb-system` to have valid Cosign cryptographic signatures issued by GitHub Actions OIDC identity.
- Unsigned or tampered images are denied admission by the Kubernetes API server.

### 5.4 Automated Dependency Management & Security Scanning

- **Dependabot (`.github/dependabot.yml`):** Continuously monitors Maven, npm, Python pip, and GitHub Actions dependencies with automated weekly pull requests.
- **Trivy Vulnerability Scanner (`ci.yml`):** Scans container images for operating system and library CVEs, failing the pipeline (`exit-code: 1`) on any unfixed `CRITICAL` vulnerability.

---

## 6. SOC 2 Type II & OWASP ASVS v4.0 Control Mapping

| Standard & Control ID | Control Name | Platform Implementation | Verification / Evidence |
|---|---|---|---|
| **SOC 2 CC6.1** | Logical Access Controls | Role-Based Access Control (ADMIN, CUSTOMER); JWT token authentication with 256-bit signing; `TenantAccessValidator` hierarchical enforcement. | `TenantIsolationAndIdorSecurityTest`, `SecurityConfig.java` |
| **SOC 2 CC6.6** | Perimeter & Network Defense | Zero-trust Kubernetes NetworkPolicies with default-deny ingress/egress; AWS WAFv2 WebACL with rate limits and reputation filters; ALB TLS 1.3 termination. | `networkpolicy.yaml`, `modules/waf/main.tf` |
| **SOC 2 CC6.7** | Data Transmission Transmission Security | Mandatory TLS 1.3 on all public ingresses; PostgreSQL enforced SSL (`rds.force_ssl = 1`); Redis in-transit encryption (`transit_encryption_enabled = true`). | `rds/main.tf`, `elasticache/main.tf`, `application-prod.yml` |
| **SOC 2 CC6.8** | Unauthorized Software Prevention & Auditing | Kyverno Cosign image signature verification; AWS CloudTrail multi-region audit logging with log digest validation; Gitleaks pre-commit scanning. | `kyverno-image-signature-policy.yaml`, `compliance.tf`, `.gitleaks.toml` |
| **SOC 2 CC7.1** | Vulnerability & Threat Monitoring | AWS GuardDuty continuous threat detection; Trivy container image scanning gating CI; Dependabot automated dependency patching. | `compliance.tf`, `ci.yml`, `dependabot.yml` |
| **OWASP ASVS 1.5** | Secure Architecture & Secrets | External Secrets Operator with AWS Secrets Manager via IRSA; Zero hardcoded secrets in version control; `ProductionSecurityValidator` startup guard. | `ProductionSecurityValidatorTest`, `externalsecret.yaml` |
| **OWASP ASVS 5.1** | Input Validation & SSRF Defense | `TargetSecurityValidator` blocking decimal, hex, octal, IPv6-mapped metadata endpoints, and DNS rebinding attacks. | `TargetSecurityValidatorTest` |
| **OWASP ASVS 10.2** | Third-Party Dependencies & Supply Chain | CycloneDX SBOM generation; Cosign container signing; SLSA provenance attestations. | `.github/workflows/ci.yml`, `.github/workflows/cd.yml` |

---

## 7. Operational Verification Checklist

Run the comprehensive security verification suite locally or in CI:

```bash
# Execute Phase 6.7 Security Hardening Verification Script
./scripts/verify-phase-6-7-security.sh

# Run complete backend security, SSRF, IDOR, and dual-key rotation tests (566 tests)
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
./mvnw test

# Run frontend tests (68 tests) and production bundle build
cd frontend && npm test -- --run && npm run build
```
