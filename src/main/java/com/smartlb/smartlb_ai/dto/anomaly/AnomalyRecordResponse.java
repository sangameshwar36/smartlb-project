package com.smartlb.smartlb_ai.dto.anomaly;

import com.smartlb.smartlb_ai.entity.AnomalyRecord;
import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalyDetectionSource;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;

import java.time.Instant;

public record AnomalyRecordResponse(
    Long id,
    Long tenantId,
    Long websiteId,
    Long backendId,
    AnomalyCategory category,
    AnomalySeverity severity,
    AnomalyDetectionSource detectionSource,
    String metricName,
    Double observedValue,
    Double baselineValue,
    Double deviationPercent,
    String explanation,
    String recommendedAction,
    String modelVersion,
    Instant detectedAt
) {
    public static AnomalyRecordResponse fromEntity(AnomalyRecord r) {
        return new AnomalyRecordResponse(
            r.getId(),
            r.getTenantId(),
            r.getWebsiteId(),
            r.getBackendId(),
            r.getCategory(),
            r.getSeverity(),
            r.getDetectionSource(),
            r.getMetricName(),
            r.getObservedValue(),
            r.getBaselineValue(),
            r.getDeviationPercent(),
            r.getExplanation(),
            r.getRecommendedAction(),
            r.getModelVersion(),
            r.getDetectedAt()
        );
    }
}
