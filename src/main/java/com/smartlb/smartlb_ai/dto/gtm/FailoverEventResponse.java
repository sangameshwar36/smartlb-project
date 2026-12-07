package com.smartlb.smartlb_ai.dto.gtm;

import com.smartlb.smartlb_ai.entity.FailoverEvent;
import com.smartlb.smartlb_ai.enums.FailoverStatus;
import com.smartlb.smartlb_ai.enums.FailoverTrigger;
import lombok.*;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FailoverEventResponse {
    private Long id;
    private Long tenantId;
    private Long websiteId;
    private String sourceRegionId;
    private String destinationRegionId;
    private FailoverTrigger triggerType;
    private FailoverStatus status;
    private String reason;
    private String initiatedBy;
    private String evidenceJson;
    private Instant detectedAt;
    private Instant completedAt;

    public static FailoverEventResponse fromEntity(FailoverEvent e) {
        return FailoverEventResponse.builder()
            .id(e.getId())
            .tenantId(e.getTenantId())
            .websiteId(e.getWebsiteId())
            .sourceRegionId(e.getSourceRegionId())
            .destinationRegionId(e.getDestinationRegionId())
            .triggerType(e.getTriggerType())
            .status(e.getStatus())
            .reason(e.getReason())
            .initiatedBy(e.getInitiatedBy())
            .evidenceJson(e.getEvidenceJson())
            .detectedAt(e.getDetectedAt())
            .completedAt(e.getCompletedAt())
            .build();
    }
}

