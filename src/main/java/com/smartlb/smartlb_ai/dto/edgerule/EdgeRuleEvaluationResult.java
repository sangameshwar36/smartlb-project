package com.smartlb.smartlb_ai.dto.edgerule;

import com.smartlb.smartlb_ai.entity.EdgeRule;
import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import com.smartlb.smartlb_ai.service.security.RateLimitResult;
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
public class EdgeRuleEvaluationResult {
    private boolean matched;
    private EdgeRule matchedRule;
    private EdgeRuleAction action;
    private int blockStatus;
    private String responseBody;
    private Map<String, String> headersToAdd;
    private Set<String> headersToRemove;
    private String rewrittenPath;
    private RateLimitResult rateLimitResult;

    public static EdgeRuleEvaluationResult allow() {
        return EdgeRuleEvaluationResult.builder()
            .matched(false)
            .action(EdgeRuleAction.ALLOW)
            .build();
    }
}
