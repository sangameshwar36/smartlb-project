package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.CostOptimizationRecommendation;
import com.smartlb.smartlb_ai.enums.OptimizationCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CostOptimizationRecommendationRepository extends JpaRepository<CostOptimizationRecommendation, Long> {
    Optional<CostOptimizationRecommendation> findByRecommendationUuid(String recommendationUuid);
    List<CostOptimizationRecommendation> findByTenantId(Long tenantId);
    List<CostOptimizationRecommendation> findByTenantIdAndStatus(Long tenantId, String status);
    List<CostOptimizationRecommendation> findByStatus(String status);
    List<CostOptimizationRecommendation> findByCategory(OptimizationCategory category);
}

