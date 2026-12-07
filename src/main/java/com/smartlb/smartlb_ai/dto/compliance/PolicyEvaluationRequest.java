package com.smartlb.smartlb_ai.dto.compliance;

import com.smartlb.smartlb_ai.dto.iac.DeclarativeManifestDto;

public record PolicyEvaluationRequest(
    boolean strictPciMode,
    boolean requireTls13,
    boolean requireRateLimitRule,
    boolean requireAuditRetention90Days,
    DeclarativeManifestDto manifest
) {}
