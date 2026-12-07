package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ScalingPolicy;
import com.smartlb.smartlb_ai.entity.Website;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ScalingPolicyRepository extends JpaRepository<ScalingPolicy, Long> {
    Optional<ScalingPolicy> findByWebsite(Website website);
    Optional<ScalingPolicy> findByWebsiteId(Long websiteId);
    boolean existsByWebsiteId(Long websiteId);
}
