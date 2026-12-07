package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.EdgeAgentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Hybrid On-Premises Edge Agent registered by a tenant to manage
 * and report private datacenter/VPC upstream backend servers.
 */
@Entity
@Table(
    name = "hybrid_edge_agents",
    indexes = {
        @Index(name = "idx_edge_agents_tenant", columnList = "tenant_id"),
        @Index(name = "idx_edge_agents_identifier", columnList = "agent_identifier", unique = true)
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HybridEdgeAgent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "agent_identifier", nullable = false, unique = true, length = 64)
    private String agentIdentifier;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "site_label", nullable = false, length = 100)
    private String siteLabel;

    @Column(name = "token_hash", nullable = false, length = 128)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EdgeAgentStatus status;

    @Column(name = "cpu_utilization_pct")
    private Double cpuUtilizationPct;

    @Column(name = "memory_utilization_pct")
    private Double memoryUtilizationPct;

    @Column(name = "local_backends_count")
    private Integer localBackendsCount;

    @Column(name = "last_heartbeat_at")
    private Instant lastHeartbeatAt;

    @Column(name = "registered_at", nullable = false, updatable = false)
    private Instant registeredAt;
}
