package com.smartlb.smartlb_ai.dto.iac;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IacPlanResult {

    private Long tenantId;
    private boolean driftDetected;
    private IacPlanSummary summary;

    @Builder.Default
    private List<IacResourceChange> changes = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IacPlanSummary {
        private int createCount;
        private int updateCount;
        private int deleteCount;
        private int noChangeCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IacResourceChange {
        private String resourceType; // WEBSITE, BACKEND, ROUTING_POLICY, EDGE_RULE
        private String resourceName;
        private String action;       // CREATE, UPDATE, NO_CHANGE, DELETE_PREVIEW
        private String details;
    }
}
