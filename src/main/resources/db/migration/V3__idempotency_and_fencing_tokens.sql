-- =============================================================================
-- SMARTLB-AI PRODUCTION DATABASE MIGRATION
-- Version: V3
-- Description: Idempotency Keys, Fencing Tokens & Distributed Reliability
-- Author: SmartLB SRE Team
-- =============================================================================

-- 1. Idempotency Records for Webhooks, Payments, and Quota Deduplication
CREATE TABLE IF NOT EXISTS idempotency_records (
    idempotency_key VARCHAR(120) PRIMARY KEY,
    tenant_id BIGINT,
    operation_type VARCHAR(60) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PROCESSING',
    response_payload TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_idempotency_expires ON idempotency_records(expires_at);
CREATE INDEX IF NOT EXISTS idx_idempotency_tenant ON idempotency_records(tenant_id);

-- 2. Add Fencing Token to Distributed Locks
-- Guarantees monotonic sequence ordering for lease-locked background coordinators
ALTER TABLE distributed_locks 
ADD COLUMN IF NOT EXISTS fencing_token BIGINT NOT NULL DEFAULT 1;

