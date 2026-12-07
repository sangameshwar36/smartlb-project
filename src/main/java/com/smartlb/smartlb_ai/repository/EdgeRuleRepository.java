package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.EdgeRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EdgeRuleRepository extends JpaRepository<EdgeRule, Long> {

    List<EdgeRule> findByWebsiteIdAndEnabledTrueOrderByPriorityAsc(Long websiteId);

    List<EdgeRule> findByWebsiteIdOrderByPriorityAsc(Long websiteId);

    List<EdgeRule> findByTenantIdAndWebsiteIdOrderByPriorityAsc(Long tenantId, Long websiteId);

    Optional<EdgeRule> findByIdAndTenantId(Long id, Long tenantId);

    Optional<EdgeRule> findByIdAndWebsiteId(Long id, Long websiteId);
}
