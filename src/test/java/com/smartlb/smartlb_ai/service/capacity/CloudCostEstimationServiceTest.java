package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.cost.CostEstimateResponse;
import com.smartlb.smartlb_ai.entity.InfrastructureResource;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.InfrastructureResourceType;
import com.smartlb.smartlb_ai.enums.ResourceStatus;
import com.smartlb.smartlb_ai.repository.CloudPricingRateRepository;
import com.smartlb.smartlb_ai.repository.InfrastructureResourceRepository;
import com.smartlb.smartlb_ai.service.capacity.provider.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("CloudCostEstimationService Unit Tests")
class CloudCostEstimationServiceTest {

    @Mock private InfrastructureResourceRepository resourceRepository;
    @Mock private CloudPricingRateRepository pricingRateRepository;

    private CloudCostEstimationService costEstimationService;

    @BeforeEach
    void setUp() {
        SelfHostedProviderAdapter selfHosted = new SelfHostedProviderAdapter();
        CloudProviderFactory providerFactory = new CloudProviderFactory(
            List.of(new AwsProviderAdapter(), new AzureProviderAdapter(), new GcpProviderAdapter(), selfHosted),
            selfHosted
        );
        costEstimationService = new CloudCostEstimationService(
            resourceRepository,
            pricingRateRepository,
            providerFactory
        );
    }

    @Test
    @DisplayName("Calculates AWS cost estimate using BigDecimal precision")
    void estimateCost_AwsProvider() {
        InfrastructureResource res = InfrastructureResource.builder()
            .resourceUuid("aws-res-1")
            .tenantId(10L)
            .name("web-backend-aws")
            .resourceType(InfrastructureResourceType.CONTAINER)
            .provider(CloudProvider.AWS)
            .region("us-east-1")
            .status(ResourceStatus.ACTIVE)
            .allocatedCpuCores(2.0)
            .allocatedMemoryMb(4096L)
            .lastObservedAt(Instant.now())
            .build();

        when(resourceRepository.findByTenantId(10L)).thenReturn(List.of(res));

        CostEstimateResponse estimate = costEstimationService.estimateCost(10L, CloudProvider.AWS, "us-east-1");

        assertThat(estimate).isNotNull();
        assertThat(estimate.provider()).isEqualTo(CloudProvider.AWS);
        assertThat(estimate.currency()).isEqualTo("USD");
        assertThat(estimate.estimatedMonthlyCost()).isGreaterThan(BigDecimal.ZERO);
        assertThat(estimate.estimatedDailyCost()).isLessThan(estimate.estimatedMonthlyCost());
        assertThat(estimate.estimatedHourlyCost()).isLessThan(estimate.estimatedDailyCost());
        assertThat(estimate.costByCategory()).containsKey("COMPUTE");
        assertThat(estimate.costByCategory()).containsKey("LOAD_BALANCING");
    }

    @Test
    @DisplayName("Calculates Self-Hosted provider cost with custom hardware model")
    void estimateCost_SelfHostedProvider() {
        InfrastructureResource res = InfrastructureResource.builder()
            .resourceUuid("onprem-1")
            .name("bare-metal-worker")
            .resourceType(InfrastructureResourceType.COMPUTE_INSTANCE)
            .provider(CloudProvider.SELF_HOSTED)
            .region("datacenter-1")
            .status(ResourceStatus.ACTIVE)
            .allocatedCpuCores(4.0)
            .allocatedMemoryMb(8192L)
            .lastObservedAt(Instant.now())
            .build();

        when(resourceRepository.findAll()).thenReturn(List.of(res));

        CostEstimateResponse estimate = costEstimationService.estimateCost(null, CloudProvider.SELF_HOSTED, "datacenter-1");

        assertThat(estimate.provider()).isEqualTo(CloudProvider.SELF_HOSTED);
        assertThat(estimate.estimatedMonthlyCost()).isGreaterThan(BigDecimal.ZERO);
    }
}
