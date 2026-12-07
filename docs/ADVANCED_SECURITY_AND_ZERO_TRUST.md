# SmartLB-AI: Advanced Security, Threat Intelligence & Zero-Trust Architecture (Phase 5.13)

This document specifies the technical architecture, security controls, and operational runbook for **Phase 5.13: Advanced Security, Threat Intelligence & Zero-Trust Architecture** in **SmartLB-AI: AI-Driven Multi-Tenant Load Balancer as a Service**.

---

## 1. Zero-Trust Security Architecture

SmartLB-AI implements the **NIST SP 800-207** Zero-Trust Architecture principle: **"Never trust, always verify."**

### Core Tenets
1. **Continuous Authorization**: Perimeter boundaries (e.g. firewalls or private networks) are never treated as trusted zones. Every single incoming request must authenticate, present cryptographically signed credentials, and undergo continuous policy evaluation.
2. **Explicit Resource & Tenant Ownership**: Access to websites, backends, routing policies, and configuration APIs strictly validates tenant membership and tenancy boundary compliance (`TenantAccessValidator` and `ZeroTrustPolicyEngine`).
3. **Least Privilege Enforcement**: Access keys, session tokens, and admin credentials carry explicit scope limitations (`ApiKeyScope`, `Role`, `SecurityPolicyScope`).
4. **Assume Breach**: System components operate under the assumption that internal nodes or downstream proxies could be compromised; sensitive tokens are never logged or stored in plaintext.

```
                      +---------------------------------------+
                      |       Client / Ingestion Edge         |
                      +-------------------+-------------------+
                                          |
                                          v
                      +---------------------------------------+
                      |       DDoS & Traffic Abuse Engine     |
                      |   - Trusted Client IP Extraction      |
                      |   - Token Bucket Rate Limiter         |
                      |   - Dynamic IP Allowlist / Denylist   |
                      |   - Automated 15-min Temporary Ban    |
                      +-------------------+-------------------+
                                          |
                                          v
                      +---------------------------------------+
                      |   WAF Inspection Engine (CRS Baseline)|
                      |   - SQLi (UNION, Tautology, DDL)      |
                      |   - XSS (<script>, onerror, pseudo)   |
                      |   - Path Traversal (../, sensitive)   |
                      |   - Command Injection (; ` |)         |
                      +-------------------+-------------------+
                                          |
                                          v
                      +---------------------------------------+
                      | Threat Intelligence & Reputation (LRU)|
                      |   - 0-100 IP Reputation Scoring       |
                      |   - Active Threat Indicators Feed     |
                      +-------------------+-------------------+
                                          |
                                          v
                      +---------------------------------------+
                      |     Continuous Zero-Trust Evaluator   |
                      |   - MFA Mandate Verification          |
                      |   - Short-Lived JWT & Session Posture |
                      |   - Multi-Tenant Boundary Check       |
                      +-------------------+-------------------+
                                          |
                                          v
                      +---------------------------------------+
                      |   SSRF & Network Boundary Protection  |
                      |   - Loopback & Link-Local Defense     |
                      |   - Cloud Metadata Service Defense    |
                      |   - RFC 1918 Private Subnet Gate      |
                      |   - Tenant VPC Whitelist Verification |
                      +-------------------+-------------------+
                                          |
                                          v
                      +---------------------------------------+
                      |       Backend Server Application      |
                      +---------------------------------------+
```

---

## 2. Advanced Authentication & Session Security

### Short-Lived Access Tokens & Cryptographic Refresh Rotation
- **Access Tokens**: Short-lived JWTs (default 15 minutes) signed with HMAC-SHA256, carrying user email, subject ID, and session UUID.
- **Refresh Tokens**: Random 256-bit cryptographically secure tokens (`SecureRandom`).
- **Cryptographic Storage**: Plaintext refresh tokens are **never stored** in the database. Only their SHA-256 hex hashes (`token_hash`) are persisted.
- **Strict Rotation & Replay Attack Protection**: Presenting an active refresh token generates a replacement token family and marks the previous token as revoked. If an attacker presents an already-used or revoked refresh token, the `SessionManagementService` immediately flags an active replay attack, revokes the entire `UserSession`, and invalidates all child tokens.

### Multi-Factor Authentication (RFC 6238 TOTP)
- Standard Time-Based One-Time Password algorithm complying with **RFC 6238** and **RFC 4226**.
- Implemented natively in Java 21 without vulnerable third-party dependencies (`javax.crypto.Mac`, `HmacSHA1`, 30-second time steps, 6-digit modulus).
- Generates standard `otpauth://totp/SmartLB-AI:<email>?secret=<base32>&issuer=SmartLB-AI` URIs compatible with Google Authenticator, Microsoft Authenticator, and Authy.
- Generates 8 single-use emergency backup recovery codes formatted as `XXXX-XXXX`.

### Concurrent Session Control & Remote Invalidation
- Tracks live device metadata (`client_ip`, `user_agent`, `device_info`, `status`, `last_activity_at`).
- Operators and users can inspect all concurrent logins and terminate specific rogue devices (`DELETE /api/v1/auth/sessions/{sessionUuid}`) or execute global emergency logout (`DELETE /api/v1/auth/sessions/all`).

---

## 3. Web Application Firewall (WAF) Engine

High-performance regex inspection engine executed inline before request dispatching:
- **CRS-942100 & CRS-942120 (SQL Injection)**: Detects `UNION SELECT`, `SELECT ... FROM`, `INSERT INTO`, boolean tautologies (`' OR 1=1`), and comment truncations (`--`).
- **CRS-941100 (Cross-Site Scripting)**: Detects inline scripts (`<script>`), pseudo-protocols (`javascript:`), and injected event attributes (`onload=`, `onerror=`).
- **CRS-930100 (Path Traversal)**: Intercepts directory climbing sequences (`../`, `..%2f`), `%2e%2e`, and sensitive system targets (`/etc/passwd`, `/etc/shadow`, `c:\windows`).
- **CRS-932100 (OS Command Injection)**: Intercepts chained shell execution delimiters (`; cat`, `| bash`, backticks `` `cmd` ``).
- Supports dual operational modes:
  - `BLOCKING`: Outright rejects malicious requests with HTTP 403 Forbidden and captures redacted evidence.
  - `DETECTION`: Logs matching signatures for passive telemetry without interrupting customer traffic.

---

## 4. Layered DDoS & Abuse Protection

- **Safe Client IP Resolution**: Extracts origin IP via `X-Forwarded-For` with validation against proxy tampering.
- **Token Bucket Rate Limiter**: Per-IP burst capacity (default 150) and continuous refill rate (100 req/sec).
- **Dynamic IP Rules**:
  - `ALLOW`: Whitelists trusted partner IPs or internal probes, bypassing rate throttles.
  - `DENY`: Drops malicious subnets immediately.
- **Automated Progressive Lockout**: Accumulating 10 consecutive bucket violations triggers an immediate 15-minute ban enforced across the edge.

---

## 5. Server-Side Request Forgery (SSRF) Boundary Defense

Protects outbound reverse-proxy dispatch, health-checks, and webhook deliveries against internal host exploitation:
- **Loopback Blocking**: Prohibits `127.0.0.0/8` and IPv6 `::1`.
- **Link-Local & Cloud Metadata Blocking**: Prohibits `169.254.169.254`, `metadata.google.internal`, and `metadata.aws.internal`.
- **Alternative Representation Bypass Detection**: Blocks hex (`0x7f000001`), octal (`0177.0.0.1`), and integer IP formats.
- **RFC 1918 Private Subnet Gating**: Prohibits `10.0.0.0/8`, `172.16.0.0/12`, and `192.168.0.0/16` by default.
- **Customer VPC Subnet Whitelisting**: Allows enterprise tenants to explicitly register private CIDR ranges (e.g. `172.20.0.0/16`) for designated backends.
- **DNS Rebinding Protection**: Pre-resolves domain names and verifies all returned `InetAddress` records before initiating outbound TCP sockets.

---

## 6. HTTP Strict Security Headers

Configured across all responses via `SecurityConfig`:
- `Strict-Transport-Security: max-age=31536000; includeSubDomains`
- `X-Content-Type-Options: nosniff`
- `X-Frame-Options: DENY`

---

## 7. Security Operations (SOC) REST API Reference

| Endpoint | Method | Role | Description |
|---|---|---|---|
| `/api/v1/security/overview` | `GET` | `ADMIN`, `TENANT_ADMIN`, `CUSTOMER` | Security posture metrics, threats, blocks, and notices |
| `/api/v1/security/threats` | `GET` | `ADMIN`, `TENANT_ADMIN`, `CUSTOMER` | Active threat indicators feed |
| `/api/v1/security/threats` | `POST` | `ADMIN` | Register threat indicator (IP, severity, score, TTL) |
| `/api/v1/security/threats/{uuid}` | `DELETE` | `ADMIN` | Deactivate threat indicator |
| `/api/v1/security/rules/ip` | `GET` | `ADMIN`, `TENANT_ADMIN`, `CUSTOMER` | List dynamic IP access rules (Allow/Deny) |
| `/api/v1/security/rules/ip` | `POST` | `ADMIN`, `TENANT_ADMIN` | Create dynamic IP CIDR rule |
| `/api/v1/security/rules/ip/{uuid}` | `DELETE` | `ADMIN`, `TENANT_ADMIN` | Deactivate dynamic IP rule |
| `/api/v1/security/mitigate` | `POST` | `ADMIN`, `TENANT_ADMIN` | Execute mitigation action (IP ban, session kill) |
| `/api/v1/security/waf/stats` | `GET` | `ADMIN`, `TENANT_ADMIN`, `CUSTOMER` | Interceptions count broken down by WAF rule type |
| `/api/v1/auth/mfa/enroll` | `POST` | Authenticated | Generate Base32 TOTP secret, QR code URI, and backup codes |
| `/api/v1/auth/mfa/verify` | `POST` | Authenticated | Verify 6-digit TOTP code and enable MFA |
| `/api/v1/auth/mfa/disable` | `POST` | Authenticated | Disable MFA |
| `/api/v1/auth/sessions/me` | `GET` | Authenticated | List active user device sessions |
| `/api/v1/auth/sessions/{uuid}` | `DELETE` | Authenticated | Revoke specific session |
| `/api/v1/auth/sessions/all` | `DELETE` | Authenticated | Remote logout from all other devices |

---

## 8. Verification & Test Evidence

### Backend Test Coverage
- `TotpServiceTest`: Verified secret generation, QR URI format, TOTP verification within tolerance window, invalid code rejection, Base32 encoding/decoding.
- `SessionManagementServiceTest`: Verified session creation, refresh token rotation, replay attack detection with session revocation, remote logout.
- `SsrfProtectionServiceTest`: Verified loopback blocking, cloud metadata blocking, hex/octal bypass blocking, RFC 1918 blocking, customer VPC allowlist.
- `WafInspectionServiceTest`: Verified SQLi, XSS, Path Traversal, and OS Command Injection blocking.
- `ThreatIntelligenceServiceTest`: Verified IP reputation scoring, indicator matching, in-memory LRU cache.
- `DdosProtectionServiceTest`: Verified client IP extraction, rate limiting, temporary ban enforcement.
- `ZeroTrustPolicyEngineTest`: Verified continuous authorization, MFA challenge requirement, risk-based rejection.
- `SecurityOperationsControllerTest`: Verified REST endpoints for posture overview, threat intelligence, and mitigations.
- `Phase513RepositoryIntegrationTest`: Verified persistence for sessions, refresh tokens, threat indicators, and IP access rules.

### Frontend Test Coverage
- `SecurityOperations.test.jsx`: 6 tests passing across header posture rendering, threat table navigation, access and active session inspection, WAF and IP rules management, zero-trust policy specifications, and automated mitigation execution.
- Total frontend test suites: 16 passed, 60 tests passed, 0 failures. Production build succeeds with Vite.

