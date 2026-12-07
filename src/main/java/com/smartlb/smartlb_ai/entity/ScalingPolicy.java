package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Scaling policy configuration for an upstream application website.
 * Specifies predictive and reactive auto-scaling parameters and safety boundaries.
 */
@Entity
@Table(
    name = "scaling_policies",
    indexes = {
        @Index(name = "idx_scaling_policy_website_id", columnList = "website_id")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_scaling_policy_website", columnNames = {"website_id"})
    }
)
public class ScalingPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "website_id", nullable = false, unique = true)
    private Website website;

    @Column(name = "min_replicas", nullable = false)
    private Integer minReplicas = 1;

    @Column(name = "max_replicas", nullable = false)
    private Integer maxReplicas = 5;

    @Column(name = "desired_replicas", nullable = false)
    private Integer desiredReplicas = 1;

    @Column(name = "scale_up_threshold_rps", nullable = false)
    private Double scaleUpThresholdRps = 20.0;

    @Column(name = "scale_down_threshold_rps", nullable = false)
    private Double scaleDownThresholdRps = 5.0;

    @Column(name = "scale_up_cooldown_seconds", nullable = false)
    private Integer scaleUpCooldownSeconds = 180;

    @Column(name = "scale_down_cooldown_seconds", nullable = false)
    private Integer scaleDownCooldownSeconds = 300;

    @Column(name = "target_rps_per_replica", nullable = false)
    private Double targetRpsPerReplica = 15.0;

    @Column(name = "target_latency_ms", nullable = false)
    private Double targetLatencyMs = 250.0;

    @Column(name = "prediction_horizon_minutes", nullable = false)
    private Integer predictionHorizonMinutes = 5;

    @Column(name = "predictive_scaling_enabled", nullable = false)
    private boolean predictiveScalingEnabled = true;

    @Column(name = "reactive_scaling_enabled", nullable = false)
    private boolean reactiveScalingEnabled = true;

    @Column(name = "max_scale_up_batch", nullable = false)
    private Integer maxScaleUpBatch = 2;

    @Column(name = "max_scale_down_batch", nullable = false)
    private Integer maxScaleDownBatch = 1;

    @Column(name = "last_scale_up_at")
    private Instant lastScaleUpAt;

    @Column(name = "last_scale_down_at")
    private Instant lastScaleDownAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version")
    private Long version;

    public ScalingPolicy() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public Website getWebsite() { return website; }
    public void setWebsite(Website website) { this.website = website; }

    public Integer getMinReplicas() { return minReplicas; }
    public void setMinReplicas(Integer minReplicas) { this.minReplicas = minReplicas; }

    public Integer getMaxReplicas() { return maxReplicas; }
    public void setMaxReplicas(Integer maxReplicas) { this.maxReplicas = maxReplicas; }

    public Integer getDesiredReplicas() { return desiredReplicas; }
    public void setDesiredReplicas(Integer desiredReplicas) { this.desiredReplicas = desiredReplicas; }

    public Double getScaleUpThresholdRps() { return scaleUpThresholdRps; }
    public void setScaleUpThresholdRps(Double scaleUpThresholdRps) { this.scaleUpThresholdRps = scaleUpThresholdRps; }

    public Double getScaleDownThresholdRps() { return scaleDownThresholdRps; }
    public void setScaleDownThresholdRps(Double scaleDownThresholdRps) { this.scaleDownThresholdRps = scaleDownThresholdRps; }

    public Integer getScaleUpCooldownSeconds() { return scaleUpCooldownSeconds; }
    public void setScaleUpCooldownSeconds(Integer scaleUpCooldownSeconds) { this.scaleUpCooldownSeconds = scaleUpCooldownSeconds; }

    public Integer getScaleDownCooldownSeconds() { return scaleDownCooldownSeconds; }
    public void setScaleDownCooldownSeconds(Integer scaleDownCooldownSeconds) { this.scaleDownCooldownSeconds = scaleDownCooldownSeconds; }

    public Double getTargetRpsPerReplica() { return targetRpsPerReplica; }
    public void setTargetRpsPerReplica(Double targetRpsPerReplica) { this.targetRpsPerReplica = targetRpsPerReplica; }

    public Double getTargetLatencyMs() { return targetLatencyMs; }
    public void setTargetLatencyMs(Double targetLatencyMs) { this.targetLatencyMs = targetLatencyMs; }

    public Integer getPredictionHorizonMinutes() { return predictionHorizonMinutes; }
    public void setPredictionHorizonMinutes(Integer predictionHorizonMinutes) { this.predictionHorizonMinutes = predictionHorizonMinutes; }

    public boolean isPredictiveScalingEnabled() { return predictiveScalingEnabled; }
    public void setPredictiveScalingEnabled(boolean predictiveScalingEnabled) { this.predictiveScalingEnabled = predictiveScalingEnabled; }

    public boolean isReactiveScalingEnabled() { return reactiveScalingEnabled; }
    public void setReactiveScalingEnabled(boolean reactiveScalingEnabled) { this.reactiveScalingEnabled = reactiveScalingEnabled; }

    public Integer getMaxScaleUpBatch() { return maxScaleUpBatch; }
    public void setMaxScaleUpBatch(Integer maxScaleUpBatch) { this.maxScaleUpBatch = maxScaleUpBatch; }

    public Integer getMaxScaleDownBatch() { return maxScaleDownBatch; }
    public void setMaxScaleDownBatch(Integer maxScaleDownBatch) { this.maxScaleDownBatch = maxScaleDownBatch; }

    public Instant getLastScaleUpAt() { return lastScaleUpAt; }
    public void setLastScaleUpAt(Instant lastScaleUpAt) { this.lastScaleUpAt = lastScaleUpAt; }

    public Instant getLastScaleDownAt() { return lastScaleDownAt; }
    public void setLastScaleDownAt(Instant lastScaleDownAt) { this.lastScaleDownAt = lastScaleDownAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
