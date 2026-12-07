package com.smartlb.smartlb_ai.dto.compliance;

import java.util.List;

public record PolicyEvaluationResult(
    boolean allowed,
    List<String> violations,
    int evaluatedRulesCount,
    List<String> complianceFrameworksChecked
) {}
