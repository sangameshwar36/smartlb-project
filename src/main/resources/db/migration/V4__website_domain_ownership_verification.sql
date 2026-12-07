-- =============================================================================
-- SMARTLB-AI PRODUCTION DATABASE MIGRATION
-- Version: V4
-- Description: Website primary-domain ownership verification (DNS TXT challenge)
-- =============================================================================
-- New websites start with domain_verified = FALSE (unless the domain is exempt) and the
-- reverse proxy refuses to route them until _smartlb-challenge.<domain> TXT "<token>"
-- has been verified.
--
-- Existing rows are grandfathered as verified (DEFAULT TRUE) so that live traffic is not
-- cut off by this deployment. To force re-verification of pre-existing websites, run e.g.:
--   UPDATE websites SET domain_verified = FALSE, domain_verified_at = NULL WHERE ...;
-- (the dashboard's "Verify" action issues a fresh token for rows without one).

ALTER TABLE websites ADD COLUMN IF NOT EXISTS domain_verified BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE websites ADD COLUMN IF NOT EXISTS verification_token VARCHAR(100);
ALTER TABLE websites ADD COLUMN IF NOT EXISTS domain_verified_at TIMESTAMP WITH TIME ZONE;

CREATE INDEX IF NOT EXISTS idx_websites_domain_verified ON websites(domain_verified) WHERE domain_verified = FALSE;
