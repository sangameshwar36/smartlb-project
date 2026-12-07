package com.smartlb.smartlb_ai.dto.governance;

public record GovernanceOverviewResponse(
        long totalAuditEvents,
        long unresolvedSecurityEvents,
        long openIncidentsCount,
        long pendingAccessReviewsCount,
        long pendingApprovalsCount,
        long totalComplianceControls,
        long validEvidenceCount,
        long activePoliciesCount) {
}
