package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.HybridEdgeAgent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface HybridEdgeAgentRepository extends JpaRepository<HybridEdgeAgent, Long> {

    List<HybridEdgeAgent> findByTenantIdOrderByRegisteredAtDesc(Long tenantId);

    Optional<HybridEdgeAgent> findByAgentIdentifier(String agentIdentifier);

    Optional<HybridEdgeAgent> findByTenantIdAndAgentIdentifier(Long tenantId, String agentIdentifier);

    boolean existsByTenantIdAndName(Long tenantId, String name);
}
