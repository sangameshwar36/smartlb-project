# SmartLB-AI Stage 11: Automated Compliance Engine & Policy-as-Code

## 1. Executive Summary & Regulatory Frameworks
SmartLB-AI Stage 11 delivers an automated, continuous compliance assessment and Policy-as-Code (PaC) enforcement framework designed for enterprise multi-tenant environments subject to rigorous regulatory audits:
- **SOC 2 Type II (Trust Services Criteria):** Security, Availability, and Confidentiality controls across logical access, network segregation, change management, and automated denial-of-service defense.
- **ISO/IEC 27001:2022:** Controls A.8.20 (Network Security), A.8.24 (Use of Cryptography), A.9.4 (Information Access Restriction), and A.12.4 (Cryptographic Logging and Monitoring).
- **PCI-DSS v4.0 (Payment Card Industry Data Security Standard):** Requirements 1.2 (Network Security Controls), 4.2 (Strong Cryptography in Transit), 6.4 (Public-Facing Web Applications), and 10.2 (Audit Log Integrity & Non-Repudiation).

---

## 2. Continuous Compliance Posture Architecture

```
                                  +---------------------------------------+
                                  |     Declarative IaC Config Sync       |
                                  |   (SmartLB CLI / Declarative GitOps)  |
                                  +---------------------------------------+
                                                      |
                                                      v
+-----------------------------+          +---------------------------+
|   React Compliance Studio   | <------> |    PolicyAsCodeEngine     |
|   (/compliance)             |          | (pre-apply IaC guardrails)|
+-----------------------------+          +---------------------------+
              |                                       |
              v                                       v
+-------------------------------------------------------------------------+
|                  ContinuousComplianceService (Backend)                  |
|  - 13 Continuous Live Control Checks (SOC 2, ISO 27001, PCI-DSS v4.0)   |
|  - Cryptographic SHA-256 Tamper-Evident Audit Log Hash Chain            |
|  - Signed JSON Evidence Bundle Generation & Digital Signature Digest    |
+-------------------------------------------------------------------------+
       |                         |                           |
       v                         v                           v
+---------------+         +---------------+           +---------------+
| SOC 2 Type II |         |   ISO 27001   |           |  PCI-DSS v4.0 |
| (5 Controls)  |         |  (4 Controls) |           |  (4 Controls) |
+---------------+         +---------------+           +---------------+
```

---

## 3. Supported Continuous Compliance Controls Matrix

| Framework | Control ID | Control Title | Continuous Evidence / Evaluation Logic | Remediation Guidance |
| :--- | :--- | :--- | :--- | :--- |
| **SOC 2** | `SOC2-CC6.1` | Logical Access & RBAC Enforcement | `TenantAccessValidator` enforces authenticated tenant isolation across all endpoints | Configure tenant role-based permissions |
| **SOC 2** | `SOC2-CC6.6` | Perimeter Security & TLS Encryption | All tenant websites terminate with TLS 1.3 or 1.2; plaintext edge entry blocked | Bind valid TLS certificates in website settings |
| **SOC 2** | `SOC2-CC6.7` | In-Transit Data Protection & Cipher Suites | Reverse proxy uses restricted, secure cipher suites (ECDHE-ECDSA/RSA) | Update reverse proxy cipher suite configuration |
| **SOC 2** | `SOC2-CC6.8` | Denial of Service & Malicious Traffic Defense | Websites maintain active `RATE_LIMIT` edge rules in L7 Rules Engine | Deploy a rate limiting edge rule in Edge Rules Studio |
| **SOC 2** | `SOC2-CC7.1` | Anomaly Detection & Incident Monitoring | ML workload prediction & autonomous anomaly detection engine enabled | Enable anomaly alerting under Monitoring settings |
| **ISO 27001** | `ISO-A.8.20` | Network Security & Segmented Upstreams | Ingress traffic routed exclusively to internal backends; metadata IPs isolated | Restrict backend pools to private VPC subnets |
| **ISO 27001** | `ISO-A.8.24` | Cryptographic Controls & Key Management | Dual-key JWT rotation enabled with active key versioning | Configure secret rotation under IRSA / Vault |
| **ISO 27001** | `ISO-A.9.4` | System Access Restriction | Multi-tenant isolation verified with tenant membership validation | Ensure user memberships are assigned to valid tenants |
| **ISO 27001** | `ISO-A.12.4` | Tamper-Evident Audit Logging | Cryptographic SHA-256 hash chaining active across all audit logs | Re-verify audit log chain integrity |
| **PCI-DSS** | `PCI-REQ-1.2` | Network Perimeter & Target Restrictions | Plaintext HTTP targets (port 80) blocked for websites in PCI mode | Convert upstream backends to HTTPS / TLS 1.3 |
| **PCI-DSS** | `PCI-REQ-4.2` | Strong Cryptography in Cardholder Data Transit | TLS 1.3 enforced for customer edge endpoints | Upgrade website minimum TLS protocol to TLS 1.3 |
| **PCI-DSS** | `PCI-REQ-6.4` | Edge Rule Engine & Injection Protection | Edge rules engine active with path filtering and rate limiting | Deploy WAF & rate-limiting edge rules |
| **PCI-DSS** | `PCI-REQ-10.2` | Immutable Audit Records & Access Tracking | Audit events persisted with category, tenant, user, and SHA-256 hash chain | Verify continuous audit persistence |

---

## 4. Cryptographic SHA-256 Tamper-Evident Hash Chain

To satisfy **PCI-DSS Req 10.2** and **ISO 27001 A.12.4**, all governance events recorded in `AuditEvent` are validated via an immutable SHA-256 cryptographic hash chain:
1. **Genesis Block:** Initial state computes digest seeded from the 64-character zero string:
   $$\text{Hash}_0 = \text{SHA-256}(\text{"0000000000000000000000000000000000000000000000000000000000000000"})$$
2. **Recursive Block Chaining:**
   $$\text{Hash}_n = \text{SHA-256}(\text{Hash}_{n-1} \parallel \text{EventId} \parallel \text{TenantId} \parallel \text{Action} \parallel \text{Timestamp})$$
3. **Continuous Verification:** `ContinuousComplianceService.verifyAuditHashChain(tenantId)` retrieves up to 100 historical audit events in chronological order, verifies each block against its predecessor, and emits a cryptographic verification report containing `verified: true/false`, `blockCount`, and `lastHash`.

---

## 5. Automated Signed JSON Compliance Evidence Bundle Export

Auditors and security teams can export an automated, tamper-evident JSON compliance evidence bundle via `GET /api/v1/tenants/{tenantId}/compliance/evidence-bundle`:
```json
{
  "bundleId": "EVD-a1b2c3d4e5f67890",
  "tenantId": 1,
  "overallScorePct": 100.0,
  "controlsCount": 13,
  "controls": [ ... ],
  "frameworkScores": {
    "SOC2_TYPE_II": 100.0,
    "ISO_27001": 100.0,
    "PCI_DSS_V4": 100.0
  },
  "exportedAt": "2026-11-24T12:00:00Z",
  "digitalSignature": "72665a398c636e24922d57cb27fa7606158dcaabc44d1a33366713bac82598af"
}
```
The `digitalSignature` represents the SHA-256 digest computed across the canonical payload:
$$\text{Signature} = \text{SHA-256}(\text{BundleId} \parallel \text{TenantId} \parallel \text{Score} \parallel \text{ControlsCount} \parallel \text{ExportedAt})$$

---

## 6. Policy-as-Code (PaC) & Declarative IaC Guardrails

The `PolicyAsCodeEngine` is integrated directly into the `DeclarativeConfigSyncService.apply()` workflow. Any attempt to sync a declarative manifest (`smartlb.yaml`) that violates security guardrails is blocked pre-apply:
1. **`requireTls13` Guardrail:** Enforces `minTlsVersion: "1.3"`. Manifests specifying TLS 1.0/1.1/1.2 fail validation.
2. **`blockPlaintextHttpUpstreamsInPciMode` Guardrail:** Rejects backend targets configured with port 80 or plaintext HTTP schemes when strict PCI mode is active.
3. **`requireRateLimitRule` Guardrail:** Demands at least one active edge rule with action `RATE_LIMIT` per website to prevent Layer 7 DoS.
4. **`requireAuditRetention90Days` Guardrail:** Verifies active audit event logging retention policies.

### Open Policy Agent (OPA) Rego Policies
- `policies/opa/smartlb_security_guardrails.rego`: Validates container security contexts (`readOnlyRootFilesystem: true`, `runAsNonRoot: true`, `drop: ["ALL"]`, and image registry whitelist).
- `policies/opa/pci_dss_strict.rego`: Enforces strict TLS 1.3 termination, SSL redirection, and upstream port restrictions.
- `policies/validate_policies.py`: Automated Python CI/CD policy validator executing test fixtures against OPA specifications.

---

## 7. REST API Endpoints

| HTTP Method | Endpoint | Description | Permissions Required |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/tenants/{tenantId}/compliance/posture` | Real-time posture score & framework breakdown | `audit:read` / Tenant Member |
| `GET` | `/api/v1/tenants/{tenantId}/compliance/controls` | List evaluated controls (optional `?framework=...`) | `audit:read` / Tenant Member |
| `GET` | `/api/v1/tenants/{tenantId}/compliance/evidence-bundle` | Export signed JSON compliance bundle | `audit:read` / Tenant Member |
| `POST` | `/api/v1/tenants/{tenantId}/compliance/policy-evaluate` | Dry-run policy evaluation on declarative manifest | `audit:read` / Tenant Member |
| `GET` | `/api/v1/tenants/{tenantId}/compliance/guardrails` | Retrieve active tenant policy guardrails | `audit:read` / Tenant Member |
| `PUT` | `/api/v1/tenants/{tenantId}/compliance/guardrails` | Update tenant policy guardrails | `ADMIN` / Tenant Admin |

---

## 8. Verification & Test Suite Summary

- **Backend Unit & Integration Tests (13 tests):**
  - `PolicyAsCodeEngineTest`: 5 unit tests verifying TLS 1.3, PCI plaintext blocking, rate limit enforcement, and clean manifest passes.
  - `ContinuousComplianceServiceTest`: 4 unit tests verifying 13 controls evaluation, posture summary, SHA-256 audit chaining, and signed evidence bundle generation.
  - `ComplianceControllerTest`: 4 WebMvc tests verifying `/posture`, `/controls`, `/evidence-bundle`, and `/policy-evaluate`.
- **Frontend Vitest Suite (4 tests):**
  - `ComplianceCenter.test.jsx`: Posture score gauge, framework tabs, guardrail toggles, and signed evidence bundle export.
- **Python Policy Validator (1 suite):**
  - `policies/validate_policies.py`: Evaluates valid & non-compliant manifests against OPA Rego rules with 100% compliance.
- **Verification Script:**
  - `./scripts/verify-stage-11-compliance.sh`: 21 automated checks passing 100%.
