package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.WafSecurityRule;
import com.smartlb.smartlb_ai.enums.WafRuleType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WafSecurityRuleRepository extends JpaRepository<WafSecurityRule, Long> {
    Optional<WafSecurityRule> findByRuleId(String ruleId);
    List<WafSecurityRule> findByEnabledTrue();
    List<WafSecurityRule> findByRuleTypeAndEnabledTrue(WafRuleType ruleType);
    long countByEnabledTrue();
}

