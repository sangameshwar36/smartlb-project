package com.smartlb.smartlb_ai.dto.observability;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * Structured diagnostic recommendation produced by the SRE operational intelligence layer.
 * Strictly classifies findings into evidence levels to avoid hallucinating causes.
 */
@Data
@Builder
public class DiagnosticFinding {
    private String title;
    private String classification; // CONFIRMED_EVIDENCE, PROBABLE_EXPLANATION, DIAGNOSTIC_HYPOTHESIS, UNKNOWN
    private String targetComponent;
    private Map<String, Object> observedMetrics;
    private String recommendedAction;
    private String runbookRef;
}

