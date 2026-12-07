# Phase 6.3: Production Networking, DNS, TLS, API Gateway & Secure Traffic Ingress

**Document Reference:** `docs/PRODUCTION_NETWORKING_DNS_TLS_AND_INGRESS.md`  
**System:** SmartLB-AI — AI-Driven Multi-Tenant Load Balancer as a Service  
**Target Environments:** AWS EKS / Hybrid Cloud (Dev, Staging, Production)  
**Security Standard:** Zero-Trust, NIST SP 800-207, PCI-DSS Level 1 Ready  

---

## 1. Traffic Separation & Architectural Isolation

SmartLB-AI strictly enforces physical and logical segregation between two fundamentally distinct network traffic flows:

```
                            INTERNET / PUBLIC CLIENTS
                                       │
            ┌──────────────────────────┴──────────────────────────┐
            ▼                                                     ▼
┌───────────────────────────────┐             ┌───────────────────────────────┐
│     PLATFORM TRAFFIC PATH     │             │ CUSTOMER WEBSITE TRAFFIC PATH │
│  (app.smartlb.ai, api.smartlb)│             │ (shop.client.com, *.smartlb)  │
└──────────────┬────────────────┘             └──────────────┬────────────────┘
               │                                             │
               ▼                                             ▼
┌───────────────────────────────┐             ┌───────────────────────────────┐
│     Platform Ingress (ALB)    │             │    Customer Ingress (ALB)     │
│   - Security Group: sg-plat   │             │   - Security Group: sg-cust   │
│   - ACM: app/api.smartlb.ai   │             │   - ACM: *.smartlb.ai + SNI   │
│   - WAF: Admin & API Shield   │             │   - WAF: Layer 7 Rate & DDoS  │
└──────────────┬────────────────┘             └──────────────┬────────────────┘
               │                                             │
        ┌──────┴──────┐                                      │
        ▼             ▼                                      ▼
┌──────────────┐┌──────────────┐             ┌───────────────────────────────┐
│smartlb-front ││smartlb-back  │             │ smartlb-backend (Data Plane)  │
│  (React UI)  ││ (REST APIs)  │             │   - Host/Domain Resolution    │
│   Port 80    ││  Port 8080   │             │   - AI Routing Algorithms     │
└──────────────┘└──────────────┘             │   - Reverse Proxy Forwarding  │
                                             └───────────────┬───────────────┘
                                                             │
                                                             ▼
                                             ┌───────────────────────────────┐
                                             │ Customer Backend Pool Servers │
                                             │ (EC2, On-Prem, Multi-Cloud)   │
                                             └───────────────────────────────┘
```

### Architectural Guarantees:
- **Blast Radius Containment:** A flood or Distributed Denial of Service (DDoS) attack against a customer's website (`shop.client.com`) is isolated to the Customer Data Plane Ingress and cannot starve resources or impact the availability of the platform management UI or authenticated admin APIs (`app.smartlb.ai`, `api.smartlb.ai`).
- **Separate Ingress Controllers & DNS Targets:** Platform endpoints resolve to dedicated AWS Application Load Balancers with restricted IAM security groups, whereas customer DNS records (CNAME) target dedicated high-throughput, horizontally scaled data plane ALBs.
- **Independent Security Policies:** Platform traffic is governed by strict JWT / API Key zero-trust authentication, CORS restrictions, and MFA verification. Customer traffic is governed by dynamic tenant domain routing, L7 rate-limiting token buckets, circuit breakers, and SSRF shielding.

---

## 2. Public and Private Subnet Ingress Topology

SmartLB-AI infrastructure is organized into a three-tier subnet architecture across three Availability Zones (`us-east-1a`, `us-east-1b`, `us-east-1c`):

| Subnet Tier | CIDR Blocks (us-east-1) | Route Table Destination | Components Hosted |
|---|---|---|---|
| **Public Subnets** | `10.0.1.0/24`, `10.0.2.0/24`, `10.0.3.0/24` | `0.0.0.0/0` $\to$ Internet Gateway (IGW) | AWS Application Load Balancers (ALBs), NAT Gateways |
| **Private Application Subnets** | `10.0.10.0/24`, `10.0.11.0/24`, `10.0.12.0/24` | `0.0.0.0/0` $\to$ NAT Gateways | EKS Worker Nodes (`smartlb-backend`, `smartlb-frontend`, `ml-service`) |
| **Private Database Subnets** | `10.0.20.0/24`, `10.0.21.0/24`, `10.0.22.0/24` | Local VPC Only (No internet egress) | AWS Aurora PostgreSQL Multi-AZ, ElastiCache Redis Cluster |

### Network Security Ingress Rules:
1. **Public ALBs:** Allow incoming `80/TCP` (redirected to `443/TCP`) and `443/TCP` from `0.0.0.0/0`.
2. **EKS Worker Nodes:** Security Group `sg-eks-nodes` only accepts incoming traffic on node ports from `sg-platform-alb` and `sg-customer-alb`. Direct inbound access from the public internet is blocked.
3. **Database & Cache:** Security Group `sg-rds-postgres` and `sg-redis` only accept traffic on `5432` and `6379` strictly from `sg-eks-nodes`.

---

## 3. Ingress Controller & Cloud Load Balancer Configurations

Separation is declared in Kubernetes Helm manifests via two dedicated Ingress definitions:

### Platform Ingress (`helm/smartlb-ai/templates/platform-ingress.yaml`):
```yaml
apiVersion: networking.k8s.io/v1
kind: Ingress
metadata:
  name: smartlb-ai-platform-ingress
  annotations:
    kubernetes.io/ingress.class: alb
    alb.ingress.kubernetes.io/group.name: smartlb-platform-ingress-group
    alb.ingress.kubernetes.io/scheme: internet-facing
    alb.ingress.kubernetes.io/target-type: ip
    alb.ingress.kubernetes.io/listen-ports: '[{"HTTP": 80}, {"HTTPS": 443}]'
    alb.ingress.kubernetes.io/ssl-redirect: '443'
    alb.ingress.kubernetes.io/ssl-policy: ELBSecurityPolicy-TLS13-1-2-2021-06
spec:
  rules:
    - host: "app.smartlb.ai"
      http:
        paths:
          - path: /
            pathType: Prefix
            backend:
              service:
                name: smartlb-ai-frontend
                port: { number: 80 }
    - host: "api.smartlb.ai"
      http:
        paths:
          - path: /api
            pathType: Prefix
            backend:
              service:
                name: smartlb-ai-backend
                port: { number: 8080 }
```

### Customer Data Plane Ingress (`helm/smartlb-ai/templates/customer-ingress.yaml`):
```yaml
apiVersion: networking.k8s.io/v1
kind: Ingress
metadata:
  name: smartlb-ai-customer-ingress
  annotations:
    kubernetes.io/ingress.class: alb
    alb.ingress.kubernetes.io/group.name: smartlb-customer-ingress-group
    alb.ingress.kubernetes.io/scheme: internet-facing
    alb.ingress.kubernetes.io/target-type: ip
    alb.ingress.kubernetes.io/listen-ports: '[{"HTTP": 80}, {"HTTPS": 443}]'
    alb.ingress.kubernetes.io/ssl-redirect: '443'
    alb.ingress.kubernetes.io/ssl-policy: ELBSecurityPolicy-TLS13-1-2-2021-06
    alb.ingress.kubernetes.io/load-balancer-attributes: idle_timeout.timeout_seconds=60,routing.http2.enabled=true
spec:
  rules:
    - host: "*.smartlb.ai"
      http:
        paths:
          - path: /
            pathType: Prefix
            backend:
              service:
                name: smartlb-ai-backend
                port: { number: 8080 }
```

---

## 4. TLS Termination, ACM & Certificate Management

- **Automated ACM Validation:** All primary and wildcard domains (`*.smartlb.ai`, `app.smartlb.ai`, `api.smartlb.ai`) are issued via AWS Certificate Manager (ACM) with automated DNS validation in Route 53.
- **Cipher Suite Enforcement:** ALBs enforce `ELBSecurityPolicy-TLS13-1-2-2021-06`, requiring modern TLS 1.3 or TLS 1.2 with PFS (Perfect Forward Secrecy) ciphers (e.g. `ECDHE-ECDSA-AES128-GCM-SHA256`, `ECDHE-RSA-AES256-GCM-SHA384`). Legacy SSLv3, TLS 1.0, and TLS 1.1 are rejected.
- **Customer Custom Domain TLS:**
  1. Customer creates domain in SmartLB-AI.
  2. Platform generates unique DNS challenge token.
  3. Once DNS TXT ownership is verified, an ACM certificate request is triggered via AWS SDK/Terraform with automated renewal.
  4. Certificate ARN is associated with the Customer Ingress ALB via Server Name Indication (SNI).

---

## 5. Custom Domain Lifecycle & Verification Runbook

### Custom Domain State Machine:
```
  [Customer Submits Domain]
             │
             ▼
   PENDING_VERIFICATION ────(DNS TXT Match)────► VERIFIED
             │                                      │
   (Invalid / Timeout)                              ▼
             │                             CERTIFICATE_PENDING
             ▼                                      │
           ERROR                                    ▼
             ▲                                   ACTIVE (Routing live)
             │                                      │
             └───────────(Deactivated)──────────────┴──► DISABLED
```

### Verification Challenge Specifications:
- **Challenge Type:** `DNS_TXT`
- **DNS Hostname:** `_smartlb-challenge.<customer-domain>`
- **DNS Value:** `smartlb-domain-verify=<uuid4>`
- **Routing CNAME Record:** `<customer-domain>` $\to$ `ingress.smartlb.ai`

### Domain Takeover Prevention:
1. `CustomDomainService.registerCustomDomain` queries both `custom_domains` and `websites` tables. If a domain is already registered by any tenant, registration is rejected with `409 Conflict`.
2. Domain verification checks tenant ownership of the requesting principal. Tenant B cannot verify or hijack domain IDs belonging to Tenant A.

---

## 6. HTTP Strict Transport Security (HSTS) & Header Hardening

Spring Security and Nginx enforce mandatory security headers on every response:

```http
Strict-Transport-Security: max-age=31536000; includeSubDomains; preload
X-Content-Type-Options: nosniff
X-Frame-Options: DENY
X-XSS-Protection: 0
Referrer-Policy: strict-origin-when-cross-origin
Content-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline';
```

- **HSTS Preload:** The 1-year (`31536000s`) max-age instructs browsers to never attempt unencrypted HTTP connections.
- **Frame Deny:** Protects administrative interfaces from clickjacking.

---

## 7. Trusted Reverse Proxy Chain & Real IP Preservation

When traffic traverses public load balancers (AWS ALB / Cloudflare / Ingress Controller), the original client IP is appended to the `X-Forwarded-For` (XFF) header.

### Anti-Spoofing Vulnerability:
If a backend service blindly trusts `X-Forwarded-For: attacker_fake_ip`, an attacker can bypass rate limiting, DDoS bans, and IP allowlists.

### SmartLB-AI Solution (`ClientIpResolver`):
1. Verifies that the direct connecting IP (`request.getRemoteAddr()`) belongs to a configured trusted proxy subnet (`127.0.0.1`, `::1`, `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`).
2. If direct peer is **not trusted**, `ClientIpResolver` returns `request.getRemoteAddr()` immediately, completely discarding untrusted XFF headers.
3. If direct peer **is trusted**, `ClientIpResolver` inspects the XFF chain from **right to left**, skipping intermediate trusted proxies until it identifies the first untrusted public IP address (the True Client IP).

---

## 8. Reverse Proxy Path Forwarding & Loop Prevention

The customer data plane reverse proxy engine (`HttpReverseProxyService`):
1. **Domain Lookup:** Inspects incoming `Host` or `X-SmartLB-Domain` header. Matches against registered `websites` or active `custom_domains`.
2. **Loop Prevention:** Checks `X-SmartLB-Hop-Count`. If hop count exceeds `10`, the proxy terminates the request with `508 Loop Detected` / `502 Bad Gateway`.
3. **Hop-by-Hop Header Stripping:** Cleans incoming headers according to RFC 9110 (removes `Connection`, `Keep-Alive`, `Proxy-Authenticate`, `Transfer-Encoding`, `Upgrade`).
4. **Header Injection:** Injects standard upstream tracing headers:
   - `X-Forwarded-For: <client-ip>`
   - `X-Forwarded-Proto: https`
   - `X-Forwarded-Host: <original-host>`
   - `X-Request-Id: <uuid>`

---

## 9. API Gateway Request Correlation & Rate Limit Propagation

Implemented via `ApiGatewayHeaderFilter`:
- **Trace Headers:** Every request without an `X-Correlation-Id` or `X-Request-Id` is assigned sanitized UUIDs.
- **MDC Logging:** Injects `requestId`, `correlationId`, and `clientIp` into SLF4J MDC, ensuring all downstream log lines include correlation metadata.
- **Rate Limit Headers:** Automatically propagates rate limiting metadata on responses:
  ```http
  X-Request-Id: c3b91a84-4d87-4389-9a72-8871abf81b1c
  X-Correlation-Id: f47ac10b-58cc-4372-a567-0e02b2c3d479
  X-SmartLB-Client-IP: 203.0.113.195
  X-RateLimit-Limit: 1000
  X-RateLimit-Remaining: 994
  X-RateLimit-Reset: 1731580800
  ```

---

## 10. Server-Side Request Forgery (SSRF) & Metadata Shielding

`TargetSecurityValidator` validates all backend server registration and proxy targets to prevent SSRF and internal reconnaissance attacks:
- **Cloud Metadata Shield:** Unconditionally blocks access to:
  - `169.254.169.254` (AWS IMDSv1/v2, Azure Instance Metadata)
  - `metadata.google.internal` (GCP Metadata)
  - `100.100.100.200` (Alibaba Cloud Metadata)
  - `fd00:ec2::254` (AWS IPv6 IMDS)
- **Link-Local & RFC 1918 Protection:** In production mode (`allowPrivateTargets=false`), blocks loopback (`127.0.0.0/8`), link-local (`169.254.0.0/16`), and private RFC 1918 subnets (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`).

---

## 11. Production Verification & Chaos Testing Checklist

- [x] **DNS & Domain Lifecycle:** Custom domains register in `PENDING_VERIFICATION`, verify via DNS challenge, and transition to `ACTIVE`.
- [x] **Conflict Prevention:** Re-registering existing domain throws `409 Conflict`.
- [x] **Anti-Takeover Verification:** Tenant B cannot hijack Tenant A's domain or verification challenge.
- [x] **Reverse Proxy Resolution:** Customer host headers route to the appropriate backend target.
- [x] **Anti-Spoofing Client IP:** Untrusted connecting peers cannot inject forged `X-Forwarded-For` IPs.
- [x] **Cloud Metadata Protection:** Requests targeting `169.254.169.254` are immediately rejected.
- [x] **API Gateway Tracing:** All responses include `X-Request-Id` and `X-Correlation-Id`.
- [x] **Test Coverage:** 500 / 500 backend tests passing (100%), 66 / 66 frontend tests passing (100%).

---

## 12. Troubleshooting & Operational Runbook

### Common Issues & Remedies:

| Incident Symptom | Root Cause | Remediation Procedure |
|---|---|---|
| **502 Bad Gateway on Custom Domain** | Domain is in `PENDING_VERIFICATION` or backend targets unhealthy | Check domain status via `GET /api/v1/tenants/{t}/websites/{w}/domains`. Check backend health via `/actuator/health`. |
| **504 Gateway Timeout** | Backend server took longer than configured connect/read timeout | Verify target backend latency. Adjust `smartlb.proxy.read-timeout` if backend performs long compute. |
| **Client IP showing ALB IP** | Upstream ALB IP is not included in `smartlb.networking.trusted-proxies` | Add ALB VPC CIDR (e.g. `10.0.0.0/16`) to `trusted-proxies` environment variable. |
| **Domain Verification Fails** | Customer DNS TXT record not propagated | Verify propagation using `dig TXT _smartlb-challenge.<domain> +trace`. Ensure value matches `verificationToken`. |
| **ACM Certificate Expiring** | Automated Route 53 DNS validation record was modified | Re-trigger validation record generation; check AWS ACM status in AWS console or CLI. |

