package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.IpAccessRule;
import com.smartlb.smartlb_ai.enums.IpRuleAction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface IpAccessRuleRepository extends JpaRepository<IpAccessRule, Long> {
    Optional<IpAccessRule> findByRuleUuid(String ruleUuid);
    List<IpAccessRule> findByActiveTrue();
    List<IpAccessRule> findByTenantIdAndActiveTrue(Long tenantId);
    List<IpAccessRule> findByTenantIdAndActionAndActiveTrue(Long tenantId, IpRuleAction action);
    List<IpAccessRule> findByTenantIdIsNullAndActiveTrue(); // Platform-wide
    long countByActionAndActiveTrue(IpRuleAction action);
}

