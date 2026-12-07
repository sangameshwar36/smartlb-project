package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.ThreatIndicatorType;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
    name = "threat_indicators",
    indexes = {
        @Index(name = "idx_threat_value", columnList = "indicator_value"),
        @Index(name = "idx_threat_type", columnList = "indicator_type"),
        @Index(name = "idx_threat_active", columnList = "active")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ThreatIndicator {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "indicator_uuid", nullable = false, unique = true, length = 100)
    private String indicatorUuid;

    @Enumerated(EnumType.STRING)
    @Column(name = "indicator_type", nullable = false, length = 50)
    private ThreatIndicatorType indicatorType;

    @Column(name = "indicator_value", nullable = false, length = 150)
    private String indicatorValue; // e.g. IP address or subnet

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 50)
    private ThreatSeverity severity;

    @Column(name = "reputation_score", nullable = false)
    @Builder.Default
    private int reputationScore = 80; // 0 (clean) to 100 (confirmed threat)

    @Column(name = "source", nullable = false, length = 50)
    private String source; // ADMIN, INTERNAL_DETECTION, EXTERNAL_FEED

    @Column(name = "source_feed_name", length = 100)
    private String sourceFeedName;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "first_observed_at", nullable = false)
    private Instant firstObservedAt;

    @Column(name = "last_observed_at", nullable = false)
    private Instant lastObservedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (firstObservedAt == null) {
            firstObservedAt = now;
        }
        if (lastObservedAt == null) {
            lastObservedAt = now;
        }
    }
}

