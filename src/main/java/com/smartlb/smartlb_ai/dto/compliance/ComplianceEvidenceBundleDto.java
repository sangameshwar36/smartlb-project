package com.smartlb.smartlb_ai.dto.compliance;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ComplianceEvidenceBundleDto(
    String bundleId,
    Long tenantId,
    Instant generatedAt,
    String signer,
    String signatureHash,
    HashChainVerificationResult hashChainVerification,
    CompliancePostureSummaryDto overallPosture,
    List<ComplianceControlDto> controls,
    Map<String, Object> activeSecuritySnapshot
) {
    public record HashChainVerificationResult(
        boolean verified,
        int recordsEvaluated,
        String latestHash,
        String statusMessage
    ) {}
}
