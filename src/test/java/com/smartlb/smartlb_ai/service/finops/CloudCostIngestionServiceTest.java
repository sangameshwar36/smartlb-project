package com.smartlb.smartlb_ai.service.finops;

import com.smartlb.smartlb_ai.dto.finops.CloudServiceCost;
import com.smartlb.smartlb_ai.dto.finops.FinOpsForecastResponse;
import com.smartlb.smartlb_ai.dto.finops.FinOpsSummaryResponse;
import com.smartlb.smartlb_ai.dto.finops.TenantUnitEconomics;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.SubscriptionPlan;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantSubscription;
import com.smartlb.smartlb_ai.entity.UsageAggregate;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.finops.provider.CloudCostProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("CloudCostIngestionService Unit Tests")
class CloudCostIngestionServiceTest {

    @Mock
    private CloudCostProvider cloudCostProvider;

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private TenantSubscriptionRepository subscriptionRepository;

    @Mock
    private UsageAggregateRepository usageRepository;

    @Mock
    private BackendServerRepository backendRepository;

    @Mock
    private WebsiteRepository websiteRepository;

    @InjectMocks
    private CloudCostIngestionService ingestionService;

    private Tenant tenant;
    private SubscriptionPlan plan;
    private TenantSubscription subscription;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(10L).name("Acme Corp").slug("acme").build();
        plan = SubscriptionPlan.builder().id(1L).name("Enterprise").priceMonthly(new BigDecimal("499.00")).build();
        subscription = TenantSubscription.builder().id(100L).tenantId(10L).tenantName("Acme Corp").plan(plan).build();
    }

    @Test
    @DisplayName("getFinOpsSummary calculates net gross profit, margins, and service breakdowns correctly")
    void getFinOpsSummary_CalculatesGrossProfitAndMargins() {
        List<CloudServiceCost> mockBreakdown = List.of(
            new CloudServiceCost("AWS EKS & EC2 Compute", new BigDecimal("150.00"), "USD", 50.0),
            new CloudServiceCost("Amazon Aurora PostgreSQL", new BigDecimal("100.00"), "USD", 33.3),
            new CloudServiceCost("Application Load Balancer & Egress", new BigDecimal("50.00"), "USD", 16.7)
        );

        when(cloudCostProvider.getCostBreakdown(anyString())).thenReturn(mockBreakdown);
        when(cloudCostProvider.getTotalCost(anyString())).thenReturn(new BigDecimal("300.00"));
        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(subscriptionRepository.findAll()).thenReturn(List.of(subscription));

        UsageAggregate aggregate = UsageAggregate.builder()
            .id(1L)
            .tenantId(10L)
            .totalRequests(1_500_000L)
            .totalBytesTransferred(10L * 1024L * 1024L * 1024L) // 10 GB
            .build();
        when(usageRepository.findAll()).thenReturn(List.of(aggregate));

        FinOpsSummaryResponse summary = ingestionService.getFinOpsSummary("2026-11");

        assertThat(summary.totalCloudSpend()).isEqualByComparingTo(new BigDecimal("300.00"));
        assertThat(summary.totalSaasMrr()).isEqualByComparingTo(new BigDecimal("499.00"));
        assertThat(summary.netGrossProfit()).isEqualByComparingTo(new BigDecimal("199.00"));
        assertThat(summary.netGrossMarginPercent()).isEqualTo(39.9);
        assertThat(summary.activeTenantsCount()).isEqualTo(1);
        assertThat(summary.totalPlatformRequests()).isEqualTo(1_500_000L);
        assertThat(summary.totalPlatformBandwidthGb()).isEqualTo(10.0);
        assertThat(summary.serviceBreakdown()).hasSize(3);
    }

    @Test
    @DisplayName("getTenantUnitEconomics computes per-tenant cost, revenue, and gross margin percentage")
    void getTenantUnitEconomics_ComputesPerTenantMetrics() {
        when(cloudCostProvider.getTotalCost(anyString())).thenReturn(new BigDecimal("300.00"));
        when(tenantRepository.count()).thenReturn(1L);
        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(subscriptionRepository.findByTenantId(10L)).thenReturn(Optional.of(subscription));

        UsageAggregate aggregate = UsageAggregate.builder()
            .id(1L)
            .tenantId(10L)
            .totalRequests(2_000_000L)
            .totalBytesTransferred(5L * 1024L * 1024L * 1024L)
            .build();
        when(usageRepository.findByTenantIdOrderByBillingPeriodStartDesc(10L)).thenReturn(List.of(aggregate));
        when(backendRepository.countByTenantId(10L)).thenReturn(2L);

        List<TenantUnitEconomics> economics = ingestionService.getTenantUnitEconomics("2026-11", null);

        assertThat(economics).hasSize(1);
        TenantUnitEconomics item = economics.get(0);
        assertThat(item.tenantId()).isEqualTo(10L);
        assertThat(item.tenantSlug()).isEqualTo("acme");
        assertThat(item.subscriptionPlan()).isEqualTo("Enterprise");
        assertThat(item.monthlyRevenue()).isEqualByComparingTo(new BigDecimal("499.00"));
        assertThat(item.activeBackendServers()).isEqualTo(2);
        assertThat(item.totalRequests()).isEqualTo(2_000_000L);
        assertThat(item.grossMargin()).isGreaterThan(BigDecimal.ZERO);
        assertThat(item.grossMarginPercent()).isGreaterThan(0.0);
    }

    @Test
    @DisplayName("getForecast extrapolates month-end spend and margin projection")
    void getForecast_ReturnsProjectedGrowthAndMargin() {
        when(cloudCostProvider.getForecastedCost(anyString())).thenReturn(new BigDecimal("330.00"));
        when(subscriptionRepository.findAll()).thenReturn(List.of(subscription));
        when(cloudCostProvider.getCostBreakdown(anyString())).thenReturn(List.of(
            new CloudServiceCost("AWS EKS", new BigDecimal("200.00"), "USD", 66.7)
        ));

        FinOpsForecastResponse forecast = ingestionService.getForecast("2026-11");

        assertThat(forecast.projectedMonthEndSpend()).isEqualByComparingTo(new BigDecimal("330.00"));
        assertThat(forecast.projectedMonthEndMrr()).isGreaterThan(new BigDecimal("499.00"));
        assertThat(forecast.projectedMargin()).isGreaterThan(BigDecimal.ZERO);
        assertThat(forecast.confidenceLevel()).isEqualTo(0.92);
        assertThat(forecast.projectedServiceBreakdown()).hasSize(1);
    }
}
