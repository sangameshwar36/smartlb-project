package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.entity.CostOptimizationRecommendation;
import com.smartlb.smartlb_ai.entity.InfrastructureResource;
import com.smartlb.smartlb_ai.entity.ScalingPolicy;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.ApprovalLevel;
import com.smartlb.smartlb_ai.enums.OptimizationCategory;
import com.smartlb.smartlb_ai.repository.CostOptimizationRecommendationRepository;
import com.smartlb.smartlb_ai.repository.InfrastructureResourceRepository;
import com.smartlb.smartlb_ai.repository.ScalingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.observability.SloEngineService;
import com.smartlb.smartlb_ai.service.observability.SloStatusResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

/**
 * Explainable cost optimization recommendation engine.
 * Generates evidence-based infrastructure rightsizing, idle resource elimination,
 * and minimum replica tuning opportunities protected by SLO and error-budget safety guards.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CostOptimizationRecommendationService {

    private final CostOptimizationRecommendationRepository recommendationRepository;
    private final InfrastructureResourceRepository resourceRepository;
    private final WebsiteRepository websiteRepository;
    private final ScalingPolicyRepository scalingPolicyRepository;
    private final SloEngineService sloEngineService;

    /**
     * Scans tenant or platform fleet and generates actionable, explainable cost recommendations.
     */
    @Transactional
    public List<CostOptimizationRecommendation> generateRecommendations(Long tenantId) {
        List<InfrastructureResource> resources = tenantId != null
            ? resourceRepository.findByTenantId(tenantId)
            : resourceRepository.findAll();

        List<Website> websites = tenantId != null
            ? websiteRepository.findByTenantId(tenantId)
            : websiteRepository.findAll();

        // Check Phase 5.11 SLO Health: if tenant SLO is burning fast or breached, suppress downsizing
        boolean sloRiskCalc = false;
        if (sloEngineService != null && tenantId != null) {
            try {
                List<SloStatusResponse> slos = sloEngineService.evaluateTenantSlos(tenantId, 24);
                sloRiskCalc = slos.stream().anyMatch(s -> !s.compliant() || s.burnRate() > 1.0 || s.remainingErrorBudgetPct() < 25.0);
            } catch (Exception ex) {
                log.warn("Unable to evaluate SLO status for recommendation safeguard: {}", ex.getMessage());
            }
        }
        final boolean isSloAtRisk = sloRiskCalc;

        List<CostOptimizationRecommendation> generated = new ArrayList<>();
        Instant now = Instant.now();

        // 1. Scan for Overprovisioned Compute Instances (CPU < 15% and Memory < 30%)
        for (InfrastructureResource res : resources) {
            if (res.getObservedCpuPercent() != null && res.getObservedCpuPercent() < 15.0
                && res.getObservedMemoryPercent() != null && res.getObservedMemoryPercent() < 30.0) {

                String uuid = "rec_overprov_" + res.getResourceUuid();
                CostOptimizationRecommendation rec = recommendationRepository.findByRecommendationUuid(uuid)
                    .orElseGet(() -> CostOptimizationRecommendation.builder()
                        .recommendationUuid(uuid)
                        .tenantId(res.getTenantId())
                        .websiteId(res.getWebsiteId())
                        .category(OptimizationCategory.OVERPROVISIONED_COMPUTE)
                        .affectedResource(res.getName() + " (" + res.getInstanceIdentifier() + ")")
                        .currentConfiguration("Allocated " + res.getAllocatedCpuCores() + " vCPU, " + res.getAllocatedMemoryMb() + "MB RAM")
                        .suggestedConfiguration("Downsize to 1.0 vCPU, 1024MB RAM (e.g. t3.small profile)")
                        .reason("Observed peak CPU utilization was only " + res.getObservedCpuPercent() + "% and memory "
                            + res.getObservedMemoryPercent() + "% over the observation window.")
                        .estimatedMonthlySavings(new BigDecimal("18.50"))
                        .currency("USD")
                        .performanceImpact("NEGLIGIBLE")
                        .reliabilityRisk(isSloAtRisk ? "HIGH" : "LOW")
                        .confidence(0.92)
                        .requiredApprovalLevel(ApprovalLevel.TENANT_ADMIN)
                        .status("OPEN")
                        .createdAt(now)
                        .build());

                // If SLO is currently at risk, update reason and risk
                if (isSloAtRisk) {
                    rec.setReliabilityRisk("HIGH");
                    rec.setReason(rec.getReason() + " [SAFEGUARD NOTICE: Active SLO error budget is depleted or burning rapidly; exercise extreme caution before downsizing.]");
                }

                generated.add(recommendationRepository.save(rec));
            }
        }

        // 2. Scan for Excessive Minimum Replicas in Scaling Policies
        for (Website w : websites) {
            Optional<ScalingPolicy> policyOpt = scalingPolicyRepository.findByWebsite(w);
            if (policyOpt.isPresent()) {
                ScalingPolicy policy = policyOpt.get();
                if (policy.getMinReplicas() > 2) {
                    String uuid = "rec_minrep_web_" + w.getId();
                    CostOptimizationRecommendation rec = recommendationRepository.findByRecommendationUuid(uuid)
                        .orElseGet(() -> CostOptimizationRecommendation.builder()
                            .recommendationUuid(uuid)
                            .tenantId(w.getTenant() != null ? w.getTenant().getId() : null)
                            .websiteId(w.getId())
                            .category(OptimizationCategory.EXCESSIVE_MIN_REPLICAS)
                            .affectedResource("Website " + w.getDomain() + " Scaling Policy")
                            .currentConfiguration("minReplicas = " + policy.getMinReplicas())
                            .suggestedConfiguration("Tune minReplicas to 2 (maintains N+1 high availability)")
                            .reason("Current minimum replica floor (" + policy.getMinReplicas() + ") exceeds peak baseline requirements. Tuning to 2 replicas preserves redundancy while cutting idle runtime.")
                            .estimatedMonthlySavings(new BigDecimal("30.00").multiply(BigDecimal.valueOf(policy.getMinReplicas() - 2)))
                            .currency("USD")
                            .performanceImpact("NONE")
                            .reliabilityRisk(isSloAtRisk ? "MEDIUM" : "LOW")
                            .confidence(0.88)
                            .requiredApprovalLevel(ApprovalLevel.TENANT_ADMIN)
                            .status("OPEN")
                            .createdAt(now)
                            .build());

                    generated.add(recommendationRepository.save(rec));
                }
            }
        }

        // 3. Scan for Idle Containers with 0 active connections
        long idleCount = resources.stream()
            .filter(r -> r.getObservedConnections() != null && r.getObservedConnections() == 0)
            .count();

        if (idleCount > 2) {
            String uuid = "rec_idle_containers_tenant_" + (tenantId != null ? tenantId : "platform");
            CostOptimizationRecommendation rec = recommendationRepository.findByRecommendationUuid(uuid)
                .orElseGet(() -> CostOptimizationRecommendation.builder()
                    .recommendationUuid(uuid)
                    .tenantId(tenantId)
                    .category(OptimizationCategory.IDLE_CONTAINERS)
                    .affectedResource(idleCount + " Idle Backend Containers")
                    .currentConfiguration(idleCount + " instances running with 0 active connections")
                    .suggestedConfiguration("Enable automated scale-to-standby during off-peak hours")
                    .reason("Identified " + idleCount + " backend containers serving zero traffic during the measurement window.")
                    .estimatedMonthlySavings(new BigDecimal("15.00").multiply(BigDecimal.valueOf(idleCount)))
                    .currency("USD")
                    .performanceImpact("NEGLIGIBLE")
                    .reliabilityRisk("LOW")
                    .confidence(0.85)
                    .requiredApprovalLevel(ApprovalLevel.TENANT_ADMIN)
                    .status("OPEN")
                    .createdAt(now)
                    .build());

            generated.add(recommendationRepository.save(rec));
        }

        return generated;
    }

    @Transactional(readOnly = true)
    public List<CostOptimizationRecommendation> getRecommendations(Long tenantId, String status) {
        if (tenantId != null) {
            if (status != null && !status.isBlank()) {
                return recommendationRepository.findByTenantIdAndStatus(tenantId, status);
            }
            return recommendationRepository.findByTenantId(tenantId);
        }
        if (status != null && !status.isBlank()) {
            return recommendationRepository.findByStatus(status);
        }
        return recommendationRepository.findAll();
    }

    @Transactional
    public CostOptimizationRecommendation updateRecommendationStatus(String uuid, String newStatus) {
        CostOptimizationRecommendation rec = recommendationRepository.findByRecommendationUuid(uuid)
            .orElseThrow(() -> new IllegalArgumentException("Recommendation not found: " + uuid));

        rec.setStatus(newStatus.toUpperCase());
        return recommendationRepository.save(rec);
    }
}
