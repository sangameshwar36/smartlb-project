# Enterprise IAM, SAML 2.0 / OIDC Single Sign-On & Granular Custom RBAC

## 1. Executive Summary

Phase 7.4 elevates SmartLB-AI into an enterprise-grade identity and access governance platform. Enterprise customers require seamless integration into corporate identity providers (Okta, Microsoft Azure AD / Entra ID, Google Workspace, Ping Identity), automated user lifecycle provisioning via SCIM 2.0, and granular Custom Role-Based Access Control (RBAC) beyond coarse OWNER/MEMBER roles.

This document details the architectural design, security protocols, API specifications, and operational controls implemented across the control plane.

---

## 2. Architecture & Components

```
+-------------------------------------------------------------------------------------------------+
|                                 ENTERPRISE IDENTITY FLOW                                        |
+-------------------------------------------------------------------------------------------------+
|                                                                                                 |
|   1. Corporate Email Discovery                                                                  |
|   [User Email: alex@acmecorp.com] ---> [/api/v1/auth/sso/discover]                              |
|                                                  |                                              |
|                                                  v                                              |
|                                       [Corporate Domain Match]                                  |
|                                      (acmecorp.com -> SAML2 / OIDC)                             |
|                                                  |                                              |
|   2. Authentication Redirect                     v                                              |
|   [Browser] ------------------------> [Enterprise IdP: Okta / Azure AD]                         |
|                                                  |                                              |
|   3. Assertion / Token Callback                  v                                              |
|   [SAML ACS / OIDC Callback] <-------------------+                                              |
|            |                                                                                    |
|            +---> [Replay Attack Cache Check] (Assertion ID deduplication)                       |
|            +---> [TargetSecurityValidator SSRF Shields] (OIDC token endpoint validation)        |
|            +---> [Just-In-Time Provisioning] (User & TenantMembership Creation)                  |
|            +---> [Mint Dual-Key JWT Session]                                                    |
|                                                                                                 |
+-------------------------------------------------------------------------------------------------+
|                                 SCIM 2.0 AUTOMATED PROVISIONING                                 |
+-------------------------------------------------------------------------------------------------+
|                                                                                                 |
|   [Okta / Azure AD SCIM Agent]                                                                  |
|                |                                                                                |
|                | Authorization: Bearer scim_live_<hex>                                          |
|                v                                                                                |
|   [/scim/v2/Users, /scim/v2/Groups]                                                             |
|                |                                                                                |
|                +---> [SHA-256 Hashed Token Verification]                                        |
|                +---> [User Lifecycle Sync: CREATE, UPDATE, PATCH, DEPROVISION]                  |
|                      (deprovisioning sets active=false, instantly revoking tenant access)        |
|                                                                                                 |
+-------------------------------------------------------------------------------------------------+
|                                 GRANULAR CUSTOM RBAC MATRIX                                     |
+-------------------------------------------------------------------------------------------------+
|                                                                                                 |
|   [Tenant Membership]                                                                           |
|          |                                                                                      |
|          +---> [Global Role: ADMIN] ----------> Full Control Plane Access                       |
|          +---> [Tenant Role: OWNER] ----------> Full Tenant Resource Access                     |
|          +---> [Tenant Role: MEMBER + CustomRole]                                               |
|                      |                                                                          |
|                      v [13 Fine-Grained Permission Scopes]                                      |
|                      - websites:read, websites:write                                            |
|                      - servers:read, servers:write                                              |
|                      - policies:read, policies:write                                            |
|                      - edge_rules:read, edge_rules:write                                        |
|                      - canary:deploy                                                            |
|                      - finops:read                                                              |
|                      - audit:read                                                               |
|                      - streaming:config                                                         |
|                      - iam:manage                                                               |
|                                                                                                 |
+-------------------------------------------------------------------------------------------------+
```

---

## 3. Key Technical Specifications

### 3.1. Per-Tenant Identity Provider Engine (`EnterpriseSsoService`)
- **Protocol Support**: SAML 2.0 and OpenID Connect (OIDC 1.0).
- **Corporate Domain Discovery**: Resolves tenant IdP configurations based on corporate email domains (e.g., `user@acmecorp.com`).
- **SAML ACS Handler**:
  - Base64 payload decoding and XML parsing of assertions (`NameID`, attributes, signatures).
  - In-memory `processedAssertionCache` rejects replayed assertion IDs with security alerts.
  - Automatic SP Metadata generation: `/api/v1/auth/sso/saml/metadata/{tenantId}`.
- **OIDC Authorization Flow**:
  - Nonce and CSRF `state` cache verification.
  - Target security validation on IdP Token endpoints preventing SSRF against internal/cloud metadata addresses.
- **Just-In-Time (JIT) Provisioning**:
  - Automatically provisions `User` and `TenantMembership` records when new corporate employees log in.
  - Configurable JIT toggle per tenant.

### 3.2. SCIM 2.0 Inbound Provisioning (`ScimProvisioningService`)
- **Standards Compliance**: RFC 7643 and RFC 7644.
- **Bearer Token Management**:
  - Tenant administrators generate Scim Bearer tokens (`scim_live_<hex>`).
  - Raw secret token is presented exactly **once** upon creation.
  - Token is hashed with SHA-256 at rest; verified via hashed lookups on inbound requests.
  - Active/revoked state and expiration timestamps enforced.
- **User Lifecycle Operations**:
  - `GET /scim/v2/Users`: List tenant members formatted as SCIM resources.
  - `GET /scim/v2/Users/{id}`: Inspect single member.
  - `POST /scim/v2/Users`: Provision new user or add existing user to tenant membership.
  - `PUT /scim/v2/Users/{id}`: Update user metadata and active state.
  - `PATCH /scim/v2/Users/{id}`: Modify active state via SCIM Patch operations (`replace` active).
  - `DELETE /scim/v2/Users/{id}`: Deprovisions user by marking `membership.setActive(false)`.
- **Groups Endpoint**:
  - `GET /scim/v2/Groups`: Exposes tenant custom roles as SCIM Groups for automated IdP group-to-role sync.

### 3.3. Granular Custom RBAC Policies
- **`PermissionScope` Enum**:
  1. `websites:read`: Read website configs and metadata.
  2. `websites:write`: Create, update, and delete websites.
  3. `servers:read`: Read backend server status and metrics.
  4. `servers:write`: Register and configure backend servers.
  5. `policies:read`: Read routing policies and traffic configs.
  6. `policies:write`: Modify load balancing and routing policies.
  7. `edge_rules:read`: Read L7 edge rules and rate limits.
  8. `edge_rules:write`: Create, edit, or purge L7 edge rules.
  9. `canary:deploy`: Trigger canary deployments and rollbacks.
  10. `finops:read`: View cloud spend, telemetry, and tenant billing.
  11. `audit:read`: View governance audit logs and security events.
  12. `streaming:config`: Configure WebSocket, SSE, and gRPC routes.
  13. `iam:manage`: Manage SSO IdPs, SCIM tokens, and custom RBAC.
- **Enforcement Engine**:
  - `TenantAccessValidator.hasPermission(tenantId, permission)`:
    - Global `ADMIN` role returns `true`.
    - Tenant `OWNER` role returns `true`.
    - Tenant `MEMBER` with `active = false` returns `false` (immediate deactivation lock).
    - Tenant `MEMBER` with assigned `CustomRole` is evaluated against `customRole.permissions.contains(permission)`.
  - `TenantAccessValidator.verifyPermission(tenantId, permission)`: Throws `AccessDeniedException` if unauthorized.

---

## 4. REST API Reference

### 4.1. Public SSO Authentication Endpoints (`/api/v1/auth/sso`)
| Method | Path | Description | Access |
|---|---|---|---|
| `GET` | `/api/v1/auth/sso/discover?email={email}` | Corporate email domain IdP discovery | Public |
| `POST` | `/api/v1/auth/sso/saml/acs` | SAML 2.0 Assertion Consumer Service (JSON & form-encoded) | Public |
| `GET` | `/api/v1/auth/sso/saml/metadata/{tenantId}` | SAML 2.0 Service Provider Metadata XML | Public |
| `POST` | `/api/v1/auth/sso/oidc/callback` | OIDC Authorization code callback | Public |

### 4.2. Tenant Enterprise IAM Management (`/api/v1/tenants/{tenantId}/iam`)
| Method | Path | Description | Access |
|---|---|---|---|
| `GET` | `/sso-config` | Retrieve tenant IdP configuration (secrets masked) | Tenant Member |
| `PUT` | `/sso-config` | Create or update SAML 2.0 / OIDC configuration | `iam:manage` |
| `DELETE` | `/sso-config` | Delete / reset tenant IdP configuration | `iam:manage` |
| `GET` | `/scim-tokens` | List generated SCIM Bearer tokens | Tenant Member |
| `POST` | `/scim-tokens` | Generate new SCIM 2.0 Bearer token (returns raw token once) | `iam:manage` |
| `DELETE` | `/scim-tokens/{tokenId}` | Revoke SCIM Bearer token | `iam:manage` |
| `GET` | `/custom-roles` | List tenant custom roles and permissions | Tenant Member |
| `POST` | `/custom-roles` | Create new custom role | `iam:manage` |
| `PUT` | `/custom-roles/{roleId}` | Update custom role | `iam:manage` |
| `DELETE` | `/custom-roles/{roleId}` | Delete custom role | `iam:manage` |
| `POST` | `/custom-roles/assign` | Assign custom role to user membership | `iam:manage` |
| `GET` | `/permissions` | List all 13 available granular permission scopes | Tenant Member |

### 4.3. Inbound SCIM 2.0 API (`/scim/v2`)
| Method | Path | Description | Header Required |
|---|---|---|---|
| `GET` | `/scim/v2/Users` | Query user memberships | `Authorization: Bearer scim_live_...` |
| `GET` | `/scim/v2/Users/{id}` | Inspect user membership | `Authorization: Bearer scim_live_...` |
| `POST` | `/scim/v2/Users` | Provision user and membership | `Authorization: Bearer scim_live_...` |
| `PUT` | `/scim/v2/Users/{id}` | Replace user details / status | `Authorization: Bearer scim_live_...` |
| `PATCH` | `/scim/v2/Users/{id}` | Patch user membership (e.g. active: false) | `Authorization: Bearer scim_live_...` |
| `DELETE` | `/scim/v2/Users/{id}` | Deprovision user (sets active=false) | `Authorization: Bearer scim_live_...` |
| `GET` | `/scim/v2/Groups` | List custom roles as SCIM Groups | `Authorization: Bearer scim_live_...` |

---

## 5. Security & Isolation Controls

1. **Assertion Replay Attack Prevention**: The in-memory cache maintains processed SAML Assertion IDs with automatic deduplication. Any attempt to replay a captured SAML assertion is immediately rejected with a security alert and audit record.
2. **SSRF Mitigation**: When configuring OIDC token endpoints and discovery URLs, `TargetSecurityValidator` ensures all URLs point to authorized public domains and strictly blocks internal RFC 1918 private IPs, loopback, and cloud metadata addresses (`169.254.169.254`).
3. **Secret Masking at Rest & in Flight**: IdP client secrets and private keys are encrypted at rest and never exposed in REST responses (`hasClientSecret: true`, `hasCertificate: true`). SCIM Bearer tokens are stored strictly as SHA-256 hashes.
4. **Immediate Deprovisioning Enforcement**: Deprovisioning via SCIM (`active = false`) locks the user out across all tenant endpoints immediately, bypassing any cached roles.
5. **Audit Logging**: All SSO logins, SCIM token generations, user provisions, deprovisions, and custom role alterations are logged with actor email, tenant ID, and timestamp under `AuditCategory.AUTHENTICATION` and `AuditCategory.AUTHORIZATION`.

---

## 6. Verification & Test Suite Summary

- **Backend JUnit Tests**:
  - `EnterpriseSsoServiceTest`: SAML assertion parsing, SP metadata generation, replay attack rejection, JIT disable rejection, OIDC CSRF validation.
  - `CustomRoleAndRbacTest`: Custom role persistence, duplicate name rejection, role assignment, PermissionScope coverage.
  - `ScimProvisioningServiceTest`: Token generation, invalid header rejection, SCIM user create/update/deprovision.
  - `EnterpriseIamControllerTest`: WebMvc mock tests for all IAM endpoints with CSRF protection and role validation.
  - `TenantAccessValidatorTest`: OWNER vs MEMBER vs CustomRole permission matrix evaluation, inactive member lockout.
- **Frontend Vitest Tests**:
  - `EnterpriseIam.test.jsx`: Header and KPI rendering, tab switching (SSO, SCIM, RBAC), SSO configuration saving, SCIM token modal, custom role modal.
- **Verification Script**:
  - `scripts/verify-phase-7-4-iam.sh`: 100% PASS (0 failures).
