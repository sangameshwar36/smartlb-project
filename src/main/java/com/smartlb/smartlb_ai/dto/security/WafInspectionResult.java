package com.smartlb.smartlb_ai.dto.security;

import com.smartlb.smartlb_ai.enums.WafActionMode;
import com.smartlb.smartlb_ai.enums.WafRuleType;
import lombok.Builder;

@Builder
public record WafInspectionResult(
    boolean passed,
    boolean blocked,
    String matchedRuleId,
    WafRuleType ruleType,
    String matchedPattern,
    WafActionMode actionTaken,
    String evidence,
    String message
) {
    public static WafInspectionResult clean() {
        return new WafInspectionResult(true, false, null, null, null, WafActionMode.DETECTION, null, "Request verified clean by WAF");
    }

    public static WafInspectionResult blocked(String ruleId, WafRuleType type, String pattern, String evidence) {
        return new WafInspectionResult(false, true, ruleId, type, pattern, WafActionMode.BLOCKING, evidence, "Request blocked by WAF rule " + ruleId);
    }

    public static WafInspectionResult detected(String ruleId, WafRuleType type, String pattern, String evidence) {
        return new WafInspectionResult(true, false, ruleId, type, pattern, WafActionMode.DETECTION, evidence, "WAF detected suspicious signature (monitoring mode) " + ruleId);
    }
}

