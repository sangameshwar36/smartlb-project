-- =============================================================================
-- SMARTLB-AI PRODUCTION DATABASE MIGRATION
-- Version: V1
-- Description: Baseline Production Schema & Referential Integrity
-- Author: SmartLB SRE Team
-- =============================================================================

-- 1. Tenants & Organizations
CREATE TABLE IF NOT EXISTS tenants (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    slug VARCHAR(100) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_tenants_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'PENDING_VERIFICATION', 'DELETED'))
);
CREATE INDEX IF NOT EXISTS idx_tenants_slug ON tenants(slug);
CREATE INDEX IF NOT EXISTS idx_tenants_status ON tenants(status);

-- 2. Users & Platform Roles
CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_users_role CHECK (role IN ('ADMIN', 'CUSTOMER'))
);
CREATE INDEX IF NOT EXISTS idx_users_email ON users(email);

-- 3. Tenant Memberships (Multi-Tenancy RBAC)
CREATE TABLE IF NOT EXISTS tenant_memberships (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    tenant_id BIGINT NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    membership_role VARCHAR(20) NOT NULL DEFAULT 'MEMBER',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_membership_user_tenant UNIQUE (user_id, tenant_id),
    CONSTRAINT chk_membership_role CHECK (membership_role IN ('OWNER', 'ADMIN', 'MEMBER', 'VIEWER'))
);
CREATE INDEX IF NOT EXISTS idx_membership_user_id ON tenant_memberships(user_id);
CREATE INDEX IF NOT EXISTS idx_membership_tenant_id ON tenant_memberships(tenant_id);

-- 4. Websites (Virtual Hosts)
CREATE TABLE IF NOT EXISTS websites (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL REFERENCES tenants(id) ON DELETE RESTRICT,
    name VARCHAR(200) NOT NULL,
    domain VARCHAR(255) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_websites_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'MAINTENANCE', 'SUSPENDED'))
);
CREATE INDEX IF NOT EXISTS idx_websites_tenant_id ON websites(tenant_id);
CREATE INDEX IF NOT EXISTS idx_websites_domain ON websites(domain);

-- 5. Custom Domains (TLS & Custom Host Ingress)
CREATE TABLE IF NOT EXISTS custom_domains (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL REFERENCES tenants(id) ON DELETE RESTRICT,
    website_id BIGINT NOT NULL REFERENCES websites(id) ON DELETE CASCADE,
    domain VARCHAR(255) NOT NULL UNIQUE,
    verification_token VARCHAR(120) NOT NULL,
    verification_method VARCHAR(30) NOT NULL DEFAULT 'DNS_TXT',
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    dns_target VARCHAR(255) NOT NULL,
    ssl_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    certificate_arn VARCHAR(255),
    last_error TEXT,
    verified_at TIMESTAMP WITH TIME ZONE,
    activated_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_custom_domains_tenant_id ON custom_domains(tenant_id);
CREATE INDEX IF NOT EXISTS idx_custom_domains_website_id ON custom_domains(website_id);
CREATE INDEX IF NOT EXISTS idx_custom_domains_domain ON custom_domains(domain);

-- 6. Backend Servers (Upstream Target Pool)
CREATE TABLE IF NOT EXISTS backend_servers (
    id BIGSERIAL PRIMARY KEY,
    website_id BIGINT NOT NULL REFERENCES websites(id) ON DELETE CASCADE,
    name VARCHAR(150) NOT NULL,
    host VARCHAR(255) NOT NULL,
    port INTEGER NOT NULL CHECK (port > 0 AND port <= 65535),
    weight INTEGER NOT NULL DEFAULT 1 CHECK (weight >= 1 AND weight <= 100),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    health_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_servers_website_host_port UNIQUE (website_id, host, port)
);
CREATE INDEX IF NOT EXISTS idx_servers_website_id ON backend_servers(website_id);

-- 7. Routing Policies
CREATE TABLE IF NOT EXISTS routing_policies (
    id BIGSERIAL PRIMARY KEY,
    website_id BIGINT NOT NULL UNIQUE REFERENCES websites(id) ON DELETE CASCADE,
    strategy VARCHAR(30) NOT NULL DEFAULT 'ROUND_ROBIN',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 8. Distributed Locks (Lease-locking coordination)
CREATE TABLE IF NOT EXISTS distributed_locks (
    lock_key VARCHAR(100) PRIMARY KEY,
    locked_by VARCHAR(150) NOT NULL,
    acquired_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dist_lock_expires ON distributed_locks(expires_at);

-- 9. Subscription Plans & Tenant Subscriptions
CREATE TABLE IF NOT EXISTS subscription_plans (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    tier VARCHAR(30) NOT NULL UNIQUE,
    monthly_price NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    annual_price NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    max_websites INTEGER NOT NULL DEFAULT 1,
    max_backends_per_website INTEGER NOT NULL DEFAULT 3,
    monthly_request_quota BIGINT NOT NULL DEFAULT 100000,
    rate_limit_per_second INTEGER NOT NULL DEFAULT 50,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS tenant_subscriptions (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL UNIQUE REFERENCES tenants(id) ON DELETE RESTRICT,
    tenant_name VARCHAR(200),
    plan_id BIGINT NOT NULL REFERENCES subscription_plans(id),
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    current_period_start TIMESTAMP WITH TIME ZONE NOT NULL,
    current_period_end TIMESTAMP WITH TIME ZONE NOT NULL,
    trial_end TIMESTAMP WITH TIME ZONE,
    grace_period_end TIMESTAMP WITH TIME ZONE,
    cancel_at_period_end BOOLEAN NOT NULL DEFAULT FALSE,
    cancelled_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_tenant_subscriptions_tenant_id ON tenant_subscriptions(tenant_id);
CREATE INDEX IF NOT EXISTS idx_tenant_subscriptions_status ON tenant_subscriptions(status);

-- 10. Usage Aggregates (Atomic Metering)
CREATE TABLE IF NOT EXISTS usage_aggregates (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    billing_period_start TIMESTAMP WITH TIME ZONE NOT NULL,
    billing_period_end TIMESTAMP WITH TIME ZONE NOT NULL,
    total_requests BIGINT NOT NULL DEFAULT 0,
    successful_requests BIGINT NOT NULL DEFAULT 0,
    failed_requests BIGINT NOT NULL DEFAULT 0,
    total_bytes_transferred BIGINT NOT NULL DEFAULT 0,
    ai_prediction_requests BIGINT NOT NULL DEFAULT 0,
    anomaly_detections BIGINT NOT NULL DEFAULT 0,
    report_generations BIGINT NOT NULL DEFAULT 0,
    peak_websites INTEGER NOT NULL DEFAULT 0,
    peak_backends INTEGER NOT NULL DEFAULT 0,
    last_updated TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_usage_aggregates_tenant_period UNIQUE (tenant_id, billing_period_start)
);
CREATE INDEX IF NOT EXISTS idx_usage_aggregates_tenant ON usage_aggregates(tenant_id);

-- 11. Database Backup & Restore Audit Log
CREATE TABLE IF NOT EXISTS database_backup_records (
    id BIGSERIAL PRIMARY KEY,
    backup_uuid VARCHAR(64) NOT NULL UNIQUE,
    backup_name VARCHAR(150) NOT NULL,
    backup_type VARCHAR(30) NOT NULL,
    storage_uri VARCHAR(500) NOT NULL,
    size_bytes BIGINT NOT NULL,
    checksum_sha256 VARCHAR(64) NOT NULL,
    encryption_algorithm VARCHAR(30) NOT NULL DEFAULT 'AES-256-GCM',
    status VARCHAR(30) NOT NULL,
    retention_days INTEGER NOT NULL DEFAULT 30,
    verified_at TIMESTAMP WITH TIME ZONE,
    verified_by VARCHAR(100),
    verification_notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_backup_status ON database_backup_records(status);
CREATE INDEX IF NOT EXISTS idx_backup_created_at ON database_backup_records(created_at);

