package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.InfrastructureResourceType;
import com.smartlb.smartlb_ai.enums.ResourceStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Represents a physical, virtual, or containerized infrastructure resource
 * tracked and observed by SmartLB-AI.
 */
@Entity
@Table(
    name = "infrastructure_resources",
    indexes = {
        @Index(name = "idx_infra_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_infra_website_id", columnList = "website_id"),
        @Index(name = "idx_infra_region", columnList = "region"),
        @Index(name = "idx_infra_status", columnList = "status")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InfrastructureResource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "resource_uuid", nullable = false, unique = true, length = 100)
    private String resourceUuid;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Column(name = "website_id")
    private Long websiteId;

    @Column(name = "region", nullable = false, length = 50)
    private String region;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false, length = 50)
    private InfrastructureResourceType resourceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 50)
    private CloudProvider provider;

    @Column(name = "instance_identifier", length = 150)
    private String instanceIdentifier;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private ResourceStatus status;

    @Column(name = "allocated_cpu_cores")
    @Builder.Default
    private Double allocatedCpuCores = 1.0;

    @Column(name = "allocated_memory_mb")
    @Builder.Default
    private Long allocatedMemoryMb = 1024L;

    @Column(name = "allocated_storage_gb")
    @Builder.Default
    private Long allocatedStorageGb = 20L;

    @Column(name = "allocated_bandwidth_mbps")
    @Builder.Default
    private Long allocatedBandwidthMbps = 100L;

    @Column(name = "observed_cpu_percent")
    private Double observedCpuPercent;

    @Column(name = "observed_memory_percent")
    private Double observedMemoryPercent;

    @Column(name = "observed_connections")
    private Integer observedConnections;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_observed_at")
    private Instant lastObservedAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (lastObservedAt == null) {
            lastObservedAt = Instant.now();
        }
        if (status == null) {
            status = ResourceStatus.ACTIVE;
        }
    }
}

