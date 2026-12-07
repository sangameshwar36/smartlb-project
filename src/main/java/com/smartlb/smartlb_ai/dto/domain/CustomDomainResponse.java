package com.smartlb.smartlb_ai.dto.domain;

import com.smartlb.smartlb_ai.entity.CustomDomain;
import com.smartlb.smartlb_ai.enums.DomainStatus;

import java.time.Instant;

public record CustomDomainResponse(
    Long id,
    Long tenantId,
    Long websiteId,
    String domain,
    String verificationToken,
    String verificationMethod,
    String verificationRecordName,
    String verificationRecordValue,
    DomainStatus status,
    String dnsTarget,
    String certificateArn,
    boolean sslEnabled,
    Instant verifiedAt,
    Instant activatedAt,
    String lastError,
    Instant createdAt
) {
    public static CustomDomainResponse fromEntity(CustomDomain entity, String baseIngressHost) {
        String recordName = "_smartlb-challenge." + entity.getDomain();
        String recordValue = entity.getVerificationToken();
        String target = entity.getDnsTarget() != null ? entity.getDnsTarget() : baseIngressHost;

        return new CustomDomainResponse(
            entity.getId(),
            entity.getTenant().getId(),
            entity.getWebsite().getId(),
            entity.getDomain(),
            entity.getVerificationToken(),
            entity.getVerificationMethod(),
            recordName,
            recordValue,
            entity.getStatus(),
            target,
            entity.getCertificateArn(),
            entity.isSslEnabled(),
            entity.getVerifiedAt(),
            entity.getActivatedAt(),
            entity.getLastError(),
            entity.getCreatedAt()
        );
    }
}

