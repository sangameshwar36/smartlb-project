package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
    name = "disaster_scenarios",
    indexes = {
        @Index(name = "idx_scenario_type", columnList = "scenario_type")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DisasterScenario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scenario_code", nullable = false, unique = true, length = 50)
    private String scenarioCode; // e.g. "DR-SCENARIO-001"

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "scenario_type", nullable = false, length = 50)
    private DisasterScenarioType scenarioType;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 30)
    private ThreatSeverity severity;

    @Column(name = "target_rto_seconds", nullable = false)
    private long targetRtoSeconds;

    @Column(name = "target_rpo_seconds", nullable = false)
    private long targetRpoSeconds;

    @Column(name = "detection_method", length = 500)
    private String detectionMethod;

    @Column(name = "recovery_procedure_runbook", length = 2000)
    private String recoveryProcedureRunbook;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
        if (updatedAt == null) updatedAt = Instant.now();
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}

