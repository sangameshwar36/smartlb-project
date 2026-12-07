package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.enums.PlanTier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {
    Optional<SubscriptionPlan> findByPlanKey(String planKey);
    Optional<SubscriptionPlan> findByTierAndIsActiveTrue(PlanTier tier);
    List<SubscriptionPlan> findByIsActiveTrue();
    boolean existsByPlanKey(String planKey);
}

