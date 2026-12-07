package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Distributed lease-lock entity backed by PostgreSQL to ensure single-leader
 * task execution, failover coordination, and scheduler de-duplication across multi-instance clusters.
 */
@Entity
@Table(
    name = "distributed_locks",
    indexes = {
        @Index(name = "idx_dist_lock_expires", columnList = "expires_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DistributedLock {

    @Id
    @Column(name = "lock_key", nullable = false, length = 100)
    private String lockKey;

    @Column(name = "locked_by", nullable = false, length = 150)
    private String lockedBy;

    @Column(name = "acquired_at", nullable = false)
    private Instant acquiredAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
}

