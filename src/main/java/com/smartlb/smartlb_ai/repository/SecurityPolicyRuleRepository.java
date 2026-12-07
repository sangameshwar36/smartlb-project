package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.SecurityPolicyRule;
import com.smartlb.smartlb_ai.enums.SecurityPolicyScope;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SecurityPolicyRuleRepository extends JpaRepository<SecurityPolicyRule, Long> {
    Optional<SecurityPolicyRule> findByPolicyUuid(String policyUuid);
    Optional<SecurityPolicyRule> findByScopeAndScopeIdAndActiveTrue(SecurityPolicyScope scope, Long scopeId);
    Optional<SecurityPolicyRule> findByScopeAndActiveTrue(SecurityPolicyScope scope);
    List<SecurityPolicyRule> findByActiveTrue();
}

