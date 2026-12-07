package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.SecurityPolicy;
import com.smartlb.smartlb_ai.enums.PolicyCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SecurityPolicyRepository extends JpaRepository<SecurityPolicy, Long> {
    Optional<SecurityPolicy> findByPolicyKey(String policyKey);

    List<SecurityPolicy> findByCategory(PolicyCategory category);

    List<SecurityPolicy> findByIsActiveTrue();

    boolean existsByPolicyKey(String policyKey);
}
