package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalyDetectionSource;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * Historical anomaly observation record.
 */
@Entity
@Table(
    name = "anomaly_records",
    indexes = {
        @Index(name = "idx_anomalies_website_id", columnList = "website_id"),
        @Index(name = "idx_anomalies_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_anomalies_category", columnList = "category"),
        @Index(name = "idx_anomalies_severity", columnList = "severity"),
        @Index(name = "idx_anomalies_detected_at", columnList = "detected_at")
    }
)
public class AnomalyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id", nullable = false)
    private Long websiteId;

    @Column(name = "backend_id")
    private Long backendId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private AnomalyCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private AnomalySeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "detection_source", nullable = false, length = 20)
    private AnomalyDetectionSource detectionSource;

    @Column(name = "metric_name", nullable = false, length = 100)
    private String metricName;

    @Column(name = "observed_value")
    private Double observedValue;

    @Column(name = "baseline_value")
    private Double baselineValue;

    @Column(name = "deviation_percent")
    private Double deviationPercent;

    @Column(name = "explanation", length = 1000)
    private String explanation;

    @Column(name = "recommended_action", length = 500)
    private String recommendedAction;

    @Column(name = "model_version", length = 100)
    private String modelVersion;

    @Column(name = "detected_at", nullable = false, updatable = false)
    private Instant detectedAt;

    public AnomalyRecord() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }

    public Long getWebsiteId() { return websiteId; }
    public void setWebsiteId(Long websiteId) { this.websiteId = websiteId; }

    public Long getBackendId() { return backendId; }
    public void setBackendId(Long backendId) { this.backendId = backendId; }

    public AnomalyCategory getCategory() { return category; }
    public void setCategory(AnomalyCategory category) { this.category = category; }

    public AnomalySeverity getSeverity() { return severity; }
    public void setSeverity(AnomalySeverity severity) { this.severity = severity; }

    public AnomalyDetectionSource getDetectionSource() { return detectionSource; }
    public void setDetectionSource(AnomalyDetectionSource detectionSource) { this.detectionSource = detectionSource; }

    public String getMetricName() { return metricName; }
    public void setMetricName(String metricName) { this.metricName = metricName; }

    public Double getObservedValue() { return observedValue; }
    public void setObservedValue(Double observedValue) { this.observedValue = observedValue; }

    public Double getBaselineValue() { return baselineValue; }
    public void setBaselineValue(Double baselineValue) { this.baselineValue = baselineValue; }

    public Double getDeviationPercent() { return deviationPercent; }
    public void setDeviationPercent(Double deviationPercent) { this.deviationPercent = deviationPercent; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public String getRecommendedAction() { return recommendedAction; }
    public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }

    public String getModelVersion() { return modelVersion; }
    public void setModelVersion(String modelVersion) { this.modelVersion = modelVersion; }

    public Instant getDetectedAt() { return detectedAt; }
    public void setDetectedAt(Instant detectedAt) { this.detectedAt = detectedAt; }

    @PrePersist
    protected void onCreate() {
        if (this.detectedAt == null) {
            this.detectedAt = Instant.now();
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long id;
        private Long tenantId;
        private Long websiteId;
        private Long backendId;
        private AnomalyCategory category;
        private AnomalySeverity severity;
        private AnomalyDetectionSource detectionSource;
        private String metricName;
        private Double observedValue;
        private Double baselineValue;
        private Double deviationPercent;
        private String explanation;
        private String recommendedAction;
        private String modelVersion;
        private Instant detectedAt;

        public Builder id(Long id) { this.id = id; return this; }
        public Builder tenantId(Long tenantId) { this.tenantId = tenantId; return this; }
        public Builder websiteId(Long websiteId) { this.websiteId = websiteId; return this; }
        public Builder backendId(Long backendId) { this.backendId = backendId; return this; }
        public Builder category(AnomalyCategory category) { this.category = category; return this; }
        public Builder severity(AnomalySeverity severity) { this.severity = severity; return this; }
        public Builder detectionSource(AnomalyDetectionSource source) { this.detectionSource = source; return this; }
        public Builder metricName(String metricName) { this.metricName = metricName; return this; }
        public Builder observedValue(Double observedValue) { this.observedValue = observedValue; return this; }
        public Builder baselineValue(Double baselineValue) { this.baselineValue = baselineValue; return this; }
        public Builder deviationPercent(Double deviationPercent) { this.deviationPercent = deviationPercent; return this; }
        public Builder explanation(String explanation) { this.explanation = explanation; return this; }
        public Builder recommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; return this; }
        public Builder modelVersion(String modelVersion) { this.modelVersion = modelVersion; return this; }
        public Builder detectedAt(Instant detectedAt) { this.detectedAt = detectedAt; return this; }

        public AnomalyRecord build() {
            AnomalyRecord r = new AnomalyRecord();
            r.setId(id);
            r.setTenantId(tenantId);
            r.setWebsiteId(websiteId);
            r.setBackendId(backendId);
            r.setCategory(category);
            r.setSeverity(severity);
            r.setDetectionSource(detectionSource);
            r.setMetricName(metricName);
            r.setObservedValue(observedValue);
            r.setBaselineValue(baselineValue);
            r.setDeviationPercent(deviationPercent);
            r.setExplanation(explanation);
            r.setRecommendedAction(recommendedAction);
            r.setModelVersion(modelVersion);
            r.setDetectedAt(detectedAt != null ? detectedAt : Instant.now());
            return r;
        }
    }
}
