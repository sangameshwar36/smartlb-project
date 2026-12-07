package com.smartlb.smartlb_ai.dto.iac;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IacApplyResult {
    private Long tenantId;
    private Instant appliedAt;
    private boolean success;
    private int websitesReconciled;
    private int backendsReconciled;
    private int edgeRulesReconciled;
    private String message;
}
