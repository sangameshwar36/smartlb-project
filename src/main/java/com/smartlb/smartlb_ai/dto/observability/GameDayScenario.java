package com.smartlb.smartlb_ai.dto.observability;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * SRE Reliability Game Day Simulation definitions and execution results.
 */
public class GameDayScenario {

    @Data
    @Builder
    public static class ScenarioDefinition {
        private String scenarioId;
        private String title;
        private String description;
        private String targetComponent;
        private String simulatedFault;
        private String safetyGuards;
        private List<String> expectedAlerts;
    }

    @Data
    @Builder
    public static class ExecutionResult {
        private String executionId;
        private String scenarioId;
        private String environment;
        private boolean success;
        private String status; // COMPLETED, BLOCKED_IN_PROD, FAILED
        private long detectionTimeMs;
        private long alertDeliveryTimeMs;
        private long mitigationTimeMs;
        private long recoveryTimeMs;
        private double dataLossPercentage;
        private String customerImpactAssessment;
        private List<String> triggeredAlertKeys;
        private String postMortemNotes;
        private Instant executedAt;
    }
}

