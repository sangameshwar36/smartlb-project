package com.smartlb.smartlb_ai.dto.edgerule;

import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DryRunSimulationResponse {
    private boolean matched;
    private Long matchedRuleId;
    private String matchedRuleName;
    private int matchedRulePriority;
    private EdgeRuleAction action;
    private int blockStatus;
    private String responseBody;
    private Map<String, String> headersToAdd;
    private Set<String> headersToRemove;
    private String rewrittenPath;
    private int botScore; // 0 - 100
    private String botRiskLevel; // LOW, MEDIUM, HIGH, CRITICAL
    private String botType; // HUMAN, AUTOMATED_TOOL, etc.
}
