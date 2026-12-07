# Enterprise Governance, Security Auditing & Compliance Management (Phase 5.9)

## Executive Summary

SmartLB-AI Phase 5.9 introduces enterprise-grade governance, immutable security auditing, threat stream detection, incident management, access governance, compliance evidence tracking, and administrative approval workflows. The architecture enforces separation of duties and cryptographic tamper-evidence across multi-tenant boundaries without degrading proxy throughput or operational telemetry.

---

## 1. Governance Architecture Overview

```
                                    ┌────────────────────────────────────────────────────────┐
                                    │               SmartLB-AI Ingress / Web                 │
                                    └──────────────────────────┬─────────────────────────────┘
                                                               │
                                         ┌─────────────────────┴─────────────────────┐
                                         │                                           │
                                 [Authentication]                           [Tenant Isolation]
                                  AuthService.java                      TenantAccessValidator.java
                                         │                                           │
                          ┌──────────────┴──────────────┐             ┌──────────────┴──────────────┐
                          │                             │             │                             │
                   [Success Event]               [Failed Login] [Cross-Tenant Access]      [Normal Traffic]
                          │                             │             │                             │
                          ▼                             ▼             ▼                             ▼
             ┌─────────────────────────┐   ┌────────────────────────────────────────┐   ┌───────────────────────┐
             │   AuditLoggingService   │   │       SecurityMonitoringService        │   │ Reverse Proxy Gateway │
             │  • Redacts Secrets      │   │  • Sliding 5-min Detection Window      │   └───────────────────────┘
             │  • Server Timestamp     │   │  • 5 Attempts -> High-Severity Signal  │
             │  • Export to CSV/JSON   │   │  • Auto-declares SecurityIncident      │
             └────────────┬────────────┘   └────────────────────┬───────────────────┘
                          │                                     │
                          ▼                                     ▼
             ┌─────────────────────────┐           ┌────────────────────────┐
             │       audit_events      │           │    security_events     │
             │  (Immutable Audit Log)  │           │   security_incidents   │
             └─────────────────────────┘           └────────────────────────┘
```

---

## 2. Immutable Audit Logging Pipeline

All administrative modifications, role elevations, authentication events, and governance decisions write immutable records to the `audit_events` database table.

### 2.1 Schema Attributes
- `event_id`: Unique identifier prefixed with `AUD-` and UUID.
- `timestamp`: Server-generated UTC instant (`Instant.now()`), non-updatable.
- `category`: `AUTHENTICATION`, `AUTHORIZATION`, `TENANT_MANAGEMENT`, `RESOURCE_MANAGEMENT`, `SECURITY`, `BILLING`, or `GOVERNANCE`.
- `action`: Specific operation code (e.g., `USER_REGISTERED`, `AUTH_LOGIN_SUCCESS`, `APPROVAL_REQUEST_DECIDED`).
- `actor_email` / `actor_role`: Identity and authority of the principal executing the action.
- `tenant_id`: Associated tenant, or null for platform-wide operations.
- `resource_type` / `resource_id`: The domain entity affected.
- `status`: `SUCCESS`, `FAILURE`, or `DENIED`.
- `metadata_json`: Sanitized metadata dictionary.

### 2.2 Strict Data Sanitization & Redaction
The audit logging engine regex-matches keys case-insensitively for sensitive tokens:
```
(?i).*(password|token|secret|key|cvv|authorization|auth|credential|pin).*
```
Any matching field is automatically replaced with `"[REDACTED]"` prior to JSON serialization. Plaintext credentials never enter logs, storage, or audit exports.

---

## 3. Real-Time Security Threat Monitoring & Incident Response

### 3.1 Failed Login Spike Detection
- In-memory sliding window tracking using `ConcurrentHashMap<String, Deque<Instant>>`.
- Threshold: $\ge 5$ failed login attempts within a 5-minute sliding window per email or IP.
- Upon threshold breach:
  1. Fires `SecurityEvent(FAILED_LOGIN_SPIKE, HIGH)`.
  2. Auto-declares a `SecurityIncident(OPEN, HIGH, AuthenticationEndpoint)` assigning incident number `SEC-XXXXXX-XXXXXX`.
  3. Window resets to prevent threat alert storming.

### 3.2 Cross-Tenant Isolation Enforcement
- `TenantAccessValidator` detects when an authenticated non-admin user attempts access to a tenant without valid `TenantMembership`.
- Records `SecurityEvent(CROSS_TENANT_VIOLATION, HIGH)`.

### 3.3 Security Incident Lifecycle
Security incidents operate independently from traffic self-healing incidents (`Incident` entity):
```
OPEN ──> INVESTIGATING ──> CONTAINED ──> RESOLVED ──> CLOSED
```
Administrators can assign dedicated lead investigators, track actions taken, and record resolution notes.

---

## 4. Access Governance & Separation of Duties

### 4.1 Periodic Review Cycles
- Automated quarterly (90-day) privilege certification cycles generated via `AccessReviewService.generateAccessReviews()`.
- Captures active user accounts, tenant memberships, and assigned system roles (`ROLE_ADMIN`, `ROLE_CUSTOMER`, etc.).

### 4.2 Separation of Duties Enforcement
Compliance frameworks strictly prohibit administrators from self-certifying their own access rights.
- Attempting to certify one's own access throws `AccessDeniedException`:
  `"Separation of duties violation: An administrator cannot certify their own access privileges."`

---

## 5. Security Policy Engine

System security behaviors are parameterized and versioned in the `security_policies` table.

### 5.1 Bootstrapped Default Policies
| Policy Key | Category | Default Parameters | Purpose |
|------------|----------|--------------------|---------|
| `AUTH_LOCKOUT_POLICY` | `AUTHENTICATION` | maxAttempts=5, lockoutMinutes=15, alertOnSpike=true | Brute force containment |
| `DATA_RETENTION_AUDIT` | `DATA_RETENTION` | auditRetentionDays=365, telemetryRetentionDays=90 | Regulatory compliance |
| `LEAST_PRIVILEGE_ENFORCEMENT` | `ACCESS` | reviewCycleDays=90, enforceSeparationOfDuties=true | Role governance |

---

## 6. Standard Compliance Controls & Evidence Registry

SmartLB-AI maps technical features to standard cybersecurity frameworks (NIST SP 800-53, SOC2 Trust Services Criteria, ISO/IEC 27001):

| Control Code | Control Title | Framework Category | SmartLB-AI Technical Implementation |
|--------------|---------------|-------------------|--------------------------------------|
| **AC-1** | Access Control Policy | Access Control | Role-based JWT security and tenant isolation |
| **AU-2** | Event Logging & Audit Generation | Audit and Accountability | Immutable `AuditEvent` log with secret redaction |
| **SC-7** | Boundary Protection & Traffic Isolation | System & Communications | Reverse proxy host header filtering & circuit breaker |
| **CP-9** | System Backup & Disaster Recovery | Contingency Planning | Cross-region high availability & active-passive failover |
| **IA-2** | Identification and Authentication | Identification & Auth | JWT verification with rate-limited login detection |

---

## 7. Two-Person Administrative Approvals

High-risk administrative operations require a two-person rule approval:
1. `PRIVILEGED_ROLE_ASSIGNMENT`: Elevating users to `ROLE_ADMIN` or privileged scopes.
2. `TENANT_SUSPENSION`: Administrative suspension of customer environments.
3. `SECURITY_POLICY_UPDATE`: Modifying global security thresholds.
4. `MANUAL_QUOTA_OVERRIDE`: Overriding tenant tier resource limits.

### Enforcement Rules
- An administrative requestor creates an `ApprovalRequest` with a 48-hour expiration TTL.
- **Self-Approval Forbidden**: If `approverEmail.equalsIgnoreCase(requestorEmail)`, request is rejected with `AccessDeniedException`.
- Expired requests automatically transition to `EXPIRED` status upon decision attempt.

---

## 8. Data Retention, Automated Pruning & Legal Holds

### 8.1 Retention Schedules
- `AUDIT_LOGS`: 365-day retention.
- `SECURITY_EVENTS`: 180-day retention.
- `SECURITY_INCIDENTS`: 730-day retention.

### 8.2 Legal Hold Safeguard
When `isLegalHold == true` on a data category, all automated pruning schedules skip that category completely. Applying or releasing a legal hold produces a high-priority audit event.

---

## 9. REST API Endpoints

All governance endpoints reside under `/api/v1/admin/governance` and require `ROLE_ADMIN`:

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/overview` | Governance executive KPIs and counter badges |
| `GET` | `/audit-logs` | Paginated audit log search (filtered by category, actor, tenant) |
| `GET` | `/audit-logs/export` | Download audit events as CSV (`text/csv`) or JSON |
| `GET` | `/security-events` | Threat stream events filtered by severity and resolution status |
| `PUT` | `/security-events/{id}/resolve` | Mark threat resolved with administrator attribution |
| `GET` | `/incidents` | Security incidents query |
| `POST` | `/incidents` | Declare new security incident |
| `PUT` | `/incidents/{id}/status` | Transition incident status (`OPEN`, `INVESTIGATING`, `CONTAINED`, `RESOLVED`, `CLOSED`) |
| `PUT` | `/incidents/{id}/assign` | Assign incident lead investigator |
| `GET` | `/access-reviews` | Privileged access certification records |
| `POST` | `/access-reviews/generate` | Trigger new 90-day review cycle |
| `PUT` | `/access-reviews/{id}/decide` | Approve or revoke privileged access (enforces separation of duties) |
| `GET` | `/policies` | List active versioned security policies |
| `POST` | `/policies` | Create or update security policy |
| `GET` | `/compliance/controls` | Compliance control catalog |
| `GET` | `/compliance/evidence` | Evidence registry artifacts |
| `POST` | `/compliance/evidence` | Upload and link evidence artifact |
| `GET` | `/approvals` | Two-person rule approval queue |
| `POST` | `/approvals` | Request privileged administrative action |
| `PUT` | `/approvals/{id}/decide` | Approve or reject pending request |
| `GET` | `/retention/policies` | Query retention schedules and legal hold flags |
| `PUT` | `/retention/policies/{category}/legal-hold` | Toggle legal hold protection |
| `POST` | `/retention/prune` | Manually execute retention pruning |

---

## 10. Automated Test Verification Summary

| Component | Test Suite | Tests Run | Result |
|-----------|------------|-----------|--------|
| **Audit Logging Engine** | `AuditLoggingServiceTest` | 3 | PASS (100%) |
| **Security Threat Stream** | `SecurityMonitoringServiceTest` | 3 | PASS (100%) |
| **Two-Person Rule** | `AdministrativeApprovalServiceTest` | 4 | PASS (100%) |
| **Access Reviews** | `AccessReviewServiceTest` | 3 | PASS (100%) |
| **Governance Repositories** | `Phase59RepositoryIntegrationTest` | 8 | PASS (100%) |
| **Governance REST Controller** | `AdminGovernanceControllerTest` | 6 | PASS (100%) |
| **Full Backend Regression** | `mvn test -pl .` | 358 | PASS (100%) |
| **Frontend UI Component** | `Governance.test.jsx` | 4 | PASS (100%) |
| **Full Frontend Regression** | `npm test -- --run` | 36 (12 suites) | PASS (100%) |
| **Production Bundle Build** | `npm run build` | 2003 modules | PASS (281ms) |

