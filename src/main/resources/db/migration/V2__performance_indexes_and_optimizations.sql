-- =============================================================================
-- SMARTLB-AI PRODUCTION DATABASE MIGRATION
-- Version: V2
-- Description: High-Throughput Composite Performance Indexes & Tenant Optimizations
-- Author: SmartLB SRE Team
-- =============================================================================

-- 1. High-frequency Reverse Proxy Domain Resolution Index
-- Eliminates table filter on website status during real-time request routing
CREATE INDEX IF NOT EXISTS idx_websites_domain_status 
ON websites(domain, status);

-- 2. Active Custom Domain Resolution Index
-- Supports sub-millisecond custom domain SNI / Host routing
CREATE INDEX IF NOT EXISTS idx_custom_domains_domain_status 
ON custom_domains(domain, status);

-- 3. Eligible Backend Pool Retrieval Index
-- Optimizes backendServerRepository.findByWebsiteAndEnabledTrue(website)
CREATE INDEX IF NOT EXISTS idx_servers_website_enabled 
ON backend_servers(website_id, enabled);

-- 4. Multi-Tenant Usage & Billing Lookup Index
-- Optimizes period range lookups for invoice generation and quota checks
CREATE INDEX IF NOT EXISTS idx_usage_aggregates_tenant_period 
ON usage_aggregates(tenant_id, billing_period_start, billing_period_end);

-- 5. API Key Verification Index
-- Accelerates SHA-256 hash matching during API gateway authentication
CREATE INDEX IF NOT EXISTS idx_api_keys_hash_status 
ON api_keys(key_hash, is_revoked);

-- 6. Regulatory Audit & Security Event Ingestion Indexes
CREATE INDEX IF NOT EXISTS idx_audit_events_tenant_created 
ON audit_events(tenant_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_security_events_tenant_created 
ON security_events(tenant_id, created_at DESC);

