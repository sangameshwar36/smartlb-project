package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.entity.CostOptimizationRecommendation;
import com.smartlb.smartlb_ai.entity.InfrastructureResource;
import com.smartlb.smartlb_ai.entity.ScalingPolicy;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.InfrastructureResourceType;
import com.smartlb.smartlb_ai.enums.OptimizationCategory;
import com.smartlb.smartlb_ai.enums.ResourceStatus;
import com.smartlb.smartlb_ai.repository.CostOptimizationRecommendationRepository;
import com.smartlb.smartlb_ai.repository.InfrastructureResourceRepository;
import com.smartlb.smartlb_ai.repository.ScalingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.observability.SloEngineService;
import com.smartlb.smartlb_ai.service.observability.SloStatusResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("CostOptimizationRecommendationService Unit Tests")
class CostOptimizationRecommendationServiceTest {

    @Mock private CostOptimizationRecommendationRepository recommendationRepository;
    @Mock private InfrastructureResourceRepository resourceRepository;
    @Mock private ScalingPolicyRepository scalingPolicyRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private SloEngineService sloEngineService;

    @InjectMocks
    private CostOptimizationRecommendationService recommendationService;

    @Test
    @DisplayName("Identifies overprovisioned compute with healthy SLO")
    void scanOpportunities_OverprovisionedCompute() {
        Long tenantId = 1L;

        InfrastructureResource underutilized = InfrastructureResource.builder()
            .resourceUuid("res-low-util")
            .tenantId(tenantId)
            .name("web-container-1")
            .instanceIdentifier("c-001")
            .resourceType(InfrastructureResourceType.CONTAINER)
            .status(ResourceStatus.ACTIVE)
            .allocatedCpuCores(4.0)
            .allocatedMemoryMb(8192L)
            .observedCpuPercent(8.5)
            .observedMemoryPercent(18.0)
            .lastObservedAt(Instant.now())
            .build();

        when(resourceRepository.findByTenantId(tenantId)).thenReturn(List.of(underutilized));
        when(websiteRepository.findByTenantId(tenantId)).thenReturn(List.of());
        when(recommendationRepository.findByRecommendationUuid(any())).thenReturn(Optional.empty());
        when(recommendationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Healthy SLO
        SloStatusResponse healthySlo = SloStatusResponse.builder()
            .sloId(1L)
            .name("Target SLO")
            .tenantId(tenantId)
            .sliType("AVAILABILITY")
            .targetValue(99.9)
            .currentValue(99.98)
            .compliant(true)
            .remainingErrorBudgetPct(80.0)
            .burnRate(0.2)
            .status("HEALTHY")
            .build();
        when(sloEngineService.evaluateTenantSlos(tenantId, 24)).thenReturn(List.of(healthySlo));

        List<CostOptimizationRecommendation> recs = recommendationService.generateRecommendations(tenantId);

        assertThat(recs).hasSize(1);
        CostOptimizationRecommendation rec = recs.get(0);
        assertThat(rec.getCategory()).isEqualTo(OptimizationCategory.OVERPROVISIONED_COMPUTE);
        assertThat(rec.getEstimatedMonthlySavings()).isGreaterThan(BigDecimal.ZERO);
        assertThat(rec.getReliabilityRisk()).isEqualTo("LOW");
    }

    @Test
    @DisplayName("Raises reliability risk flag when SLO error budget is burning rapidly")
    void scanOpportunities_SloSafeguardWarning() {
        Long tenantId = 2L;

        InfrastructureResource underutilized = InfrastructureResource.builder()
            .resourceUuid("res-slo-risk")
            .tenantId(tenantId)
            .name("web-container-slo")
            .instanceIdentifier("c-002")
            .resourceType(InfrastructureResourceType.CONTAINER)
            .status(ResourceStatus.ACTIVE)
            .allocatedCpuCores(4.0)
            .allocatedMemoryMb(8192L)
            .observedCpuPercent(5.0)
            .observedMemoryPercent(20.0)
            .lastObservedAt(Instant.now())
            .build();

        when(resourceRepository.findByTenantId(tenantId)).thenReturn(List.of(underutilized));
        when(websiteRepository.findByTenantId(tenantId)).thenReturn(List.of());
        when(recommendationRepository.findByRecommendationUuid(any())).thenReturn(Optional.empty());
        when(recommendationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Degraded SLO with fast burn rate
        SloStatusResponse degradedSlo = SloStatusResponse.builder()
            .sloId(2L)
            .name("Critical Gateway")
            .tenantId(tenantId)
            .sliType("AVAILABILITY")
            .targetValue(99.9)
            .currentValue(99.2)
            .compliant(false)
            .remainingErrorBudgetPct(10.0)
            .burnRate(3.5)
            .status("BREACHED")
            .build();
        when(sloEngineService.evaluateTenantSlos(tenantId, 24)).thenReturn(List.of(degradedSlo));

        List<CostOptimizationRecommendation> recs = recommendationService.generateRecommendations(tenantId);

        assertThat(recs).hasSize(1);
        CostOptimizationRecommendation rec = recs.get(0);
        assertThat(rec.getReliabilityRisk()).isEqualTo("HIGH");
        assertThat(rec.getReason()).contains("SAFEGUARD NOTICE");
    }
}
