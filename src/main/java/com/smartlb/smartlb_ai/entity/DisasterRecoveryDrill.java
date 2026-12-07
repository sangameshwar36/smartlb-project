package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import com.smartlb.smartlb_ai.enums.DrillStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
    name = "dr_drills",
    indexes = {
        @Index(name = "idx_drill_uuid", columnList = "drill_uuid"),
        @Index(name = "idx_drill_status", columnList = "status")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DisasterRecoveryDrill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "drill_uuid", nullable = false, unique = true, length = 64)
    private String drillUuid;

    @Enumerated(EnumType.STRING)
    @Column(name = "scenario_type", nullable = false, length = 50)
    private DisasterScenarioType scenarioType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private DrillStatus status;

    @Column(name = "initiated_by", nullable = false, length = 100)
    private String initiatedBy;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "measured_rto_seconds")
    private Long measuredRtoSeconds;

    @Column(name = "measured_rpo_seconds")
    private Long measuredRpoSeconds;

    @Column(name = "target_rto_seconds", nullable = false)
    private long targetRtoSeconds;

    @Column(name = "target_rpo_seconds", nullable = false)
    private long targetRpoSeconds;

    @Column(name = "rto_met")
    private Boolean rtoMet;

    @Column(name = "rpo_met")
    private Boolean rpoMet;

    @Column(name = "execution_log", length = 4000)
    private String executionLog;

    @Column(name = "verification_notes", length = 2000)
    private String verificationNotes;
}

