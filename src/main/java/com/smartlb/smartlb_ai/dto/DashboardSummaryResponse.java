package com.smartlb.smartlb_ai.dto;

/**
 * High-level configuration summary counts for a tenant's dashboard.
 *
 * <p>Represents persisted configuration counts only — not live health metrics.
 */
public record DashboardSummaryResponse(
    long totalWebsites,
    long totalServers,
    long enabledServers,
    long totalPolicies
) {}
