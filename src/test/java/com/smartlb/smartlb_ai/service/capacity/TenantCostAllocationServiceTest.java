package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.cost.CostEstimateResponse;
import com.smartlb.smartlb_ai.dto.cost.TenantCostAllocationResponse;
import com.smartlb.smartlb_ai.entity.InfrastructureResource;
import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantSubscription;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.CostAllocationMethod;
import com.smartlb.smartlb_ai.enums.SubscriptionStatus;
import com.smartlb.smartlb_ai.repository.InfrastructureResourceRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.TenantSubscriptionRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("TenantCostAllocationService Unit Tests")
class TenantCostAllocationServiceTest {

    @Mock private InfrastructureResourceRepository resourceRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private TenantRepository tenantRepository;
    @Mock private TenantSubscriptionRepository subscriptionRepository;
    @Mock private CloudCostEstimationService costEstimationService;

    @InjectMocks
    private TenantCostAllocationService tenantCostAllocationService;

    private Tenant sampleTenant;
    private TenantSubscription sampleSubscription;

    @BeforeEach
    void setUp() {
        sampleTenant = Tenant.builder()
            .id(5L)
            .name("Acme Corp")
            .slug("acme")
            .build();

        SubscriptionPlan proPlan = SubscriptionPlan.builder()
            .name("Pro Enterprise")
            .priceMonthly(new BigDecimal("199.00"))
            .build();

        sampleSubscription = TenantSubscription.builder()
            .plan(proPlan)
            .status(SubscriptionStatus.ACTIVE)
            .build();
    }

    @Test
    @DisplayName("Calculates tenant cost allocation and gross margin against subscription")
    void calculateTenantCostAllocation_Success() {
        Long tenantId = 5L;
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(sampleTenant));

        InfrastructureResource r1 = InfrastructureResource.builder()
            .resourceUuid("res-t5-1")
            .tenantId(tenantId)
            .build();
        when(resourceRepository.findByTenantId(tenantId)).thenReturn(List.of(r1));
        when(resourceRepository.count()).thenReturn(10L);
        when(tenantRepository.count()).thenReturn(5L);

        Website w1 = new Website();
        w1.setId(50L);
        w1.setDomain("store.customer.com");
        when(websiteRepository.findByTenantId(tenantId)).thenReturn(List.of(w1));

        CostEstimateResponse platformBaseline = CostEstimateResponse.builder()
            .provider(CloudProvider.AWS)
            .region("us-east-1")
            .currency("USD")
            .estimatedMonthlyCost(new BigDecimal("500.00"))
            .estimatedDailyCost(new BigDecimal("16.67"))
            .estimatedHourlyCost(new BigDecimal("0.69"))
            .costByCategory(Map.of("COMPUTE", new BigDecimal("400.00"), "LOAD_BALANCING", new BigDecimal("100.00")))
            .items(List.of())
            .build();

        CostEstimateResponse tenantDirect = CostEstimateResponse.builder()
            .provider(CloudProvider.AWS)
            .region("us-east-1")
            .currency("USD")
            .estimatedMonthlyCost(new BigDecimal("40.00"))
            .estimatedDailyCost(new BigDecimal("1.33"))
            .estimatedHourlyCost(new BigDecimal("0.06"))
            .costByCategory(Map.of("COMPUTE", new BigDecimal("40.00")))
            .items(List.of())
            .build();

        when(costEstimationService.estimateCost(null, CloudProvider.AWS, "us-east-1")).thenReturn(platformBaseline);
        when(costEstimationService.estimateCost(tenantId, CloudProvider.AWS, "us-east-1")).thenReturn(tenantDirect);
        when(subscriptionRepository.findByTenantId(tenantId)).thenReturn(Optional.of(sampleSubscription));

        TenantCostAllocationResponse response = tenantCostAllocationService.calculateTenantAllocation(
            tenantId, CostAllocationMethod.MEASURED_UTILIZATION, CloudProvider.AWS
        );

        assertThat(response).isNotNull();
        assertThat(response.tenantId()).isEqualTo(tenantId);
        assertThat(response.directInfrastructureCost()).isEqualByComparingTo(new BigDecimal("40.00"));
        assertThat(response.sharedInfrastructureCost()).isGreaterThan(BigDecimal.ZERO);
        assertThat(response.allocatedTotalCost()).isGreaterThan(response.directInfrastructureCost());
        assertThat(response.estimatedCustomerCharge()).isEqualByComparingTo(new BigDecimal("199.00"));
        assertThat(response.estimatedGrossMargin()).isGreaterThan(BigDecimal.ZERO);
        assertThat(response.estimatedGrossMarginPercent()).isGreaterThan(50.0);
    }
}
