package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.cost.CostBreakdownItem;
import com.smartlb.smartlb_ai.dto.cost.CostEstimateResponse;
import com.smartlb.smartlb_ai.dto.cost.TenantCostAllocationResponse;
import com.smartlb.smartlb_ai.entity.InfrastructureResource;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantSubscription;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.CostAllocationMethod;
import com.smartlb.smartlb_ai.repository.InfrastructureResourceRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.TenantSubscriptionRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Service calculating multi-model shared infrastructure cost allocation per tenant.
 * Transparently separates direct dedicated backend expenses from shared proxy plane overhead
 * and evaluates gross profit margins against SaaS subscription charges.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantCostAllocationService {

    private final TenantRepository tenantRepository;
    private final WebsiteRepository websiteRepository;
    private final InfrastructureResourceRepository resourceRepository;
    private final TenantSubscriptionRepository subscriptionRepository;
    private final CloudCostEstimationService costEstimationService;

    /**
     * Calculates infrastructure cost allocation for a given tenant using the requested allocation model.
     */
    @Transactional(readOnly = true)
    public TenantCostAllocationResponse calculateTenantAllocation(
        Long tenantId,
        CostAllocationMethod allocationMethod,
        CloudProvider provider
    ) {
        Tenant tenant = tenantRepository.findById(tenantId)
            .orElseThrow(() -> new IllegalArgumentException("Tenant not found: " + tenantId));

        CostAllocationMethod method = allocationMethod != null ? allocationMethod : CostAllocationMethod.DIRECT_OWNERSHIP;
        CloudProvider cloudProvider = provider != null ? provider : CloudProvider.SELF_HOSTED;

        // 1. Direct tenant resources
        List<InfrastructureResource> tenantResources = resourceRepository.findByTenantId(tenantId);
        List<Website> websites = websiteRepository.findByTenantId(tenantId);

        // Estimate full platform baseline
        CostEstimateResponse platformCost = costEstimationService.estimateCost(null, cloudProvider, "us-east-1");
        CostEstimateResponse tenantCost = costEstimationService.estimateCost(tenantId, cloudProvider, "us-east-1");

        BigDecimal directCost = tenantCost.estimatedMonthlyCost();

        // 2. Shared Load Balancer & Platform Infrastructure Cost
        // Total platform load balancing plane cost
        BigDecimal platformSharedCost = platformCost.costByCategory().getOrDefault("LOAD_BALANCING", new BigDecimal("15.00"));

        BigDecimal sharedAllocation = BigDecimal.ZERO;
        long totalTenants = Math.max(1L, tenantRepository.count());

        switch (method) {
            case MEASURED_UTILIZATION -> {
                // Shared cost split by relative tenant resource weight
                long totalResources = Math.max(1L, resourceRepository.count());
                BigDecimal ratio = BigDecimal.valueOf(tenantResources.size())
                    .divide(BigDecimal.valueOf(totalResources), 4, RoundingMode.HALF_UP);
                sharedAllocation = platformSharedCost.multiply(ratio).setScale(2, RoundingMode.HALF_UP);
            }
            case REQUEST_VOLUME_PROPORTIONAL -> {
                // Split proportionally based on request throughput share
                // Standard assumed share based on active websites
                long totalWebsites = Math.max(1L, websiteRepository.count());
                BigDecimal ratio = BigDecimal.valueOf(websites.size())
                    .divide(BigDecimal.valueOf(totalWebsites), 4, RoundingMode.HALF_UP);
                sharedAllocation = platformSharedCost.multiply(ratio).setScale(2, RoundingMode.HALF_UP);
            }
            case DIRECT_OWNERSHIP -> {
                // Flat even share of shared management plane
                sharedAllocation = platformSharedCost.divide(BigDecimal.valueOf(totalTenants), 2, RoundingMode.HALF_UP);
            }
        }

        BigDecimal allocatedTotalCost = directCost.add(sharedAllocation).setScale(2, RoundingMode.HALF_UP);

        // 3. Customer SaaS charge from Phase 5.8 Subscription
        Optional<TenantSubscription> subOpt = subscriptionRepository.findByTenantId(tenantId);
        BigDecimal customerCharge = subOpt.map(sub -> sub.getPlan().getPriceMonthly())
            .orElse(new BigDecimal("49.00"));

        BigDecimal grossMargin = customerCharge.subtract(allocatedTotalCost).setScale(2, RoundingMode.HALF_UP);
        double grossMarginPercent = customerCharge.compareTo(BigDecimal.ZERO) > 0
            ? grossMargin.divide(customerCharge, 4, RoundingMode.HALF_UP).doubleValue() * 100.0
            : 0.0;
        grossMarginPercent = Math.round(grossMarginPercent * 10.0) / 10.0;

        // Breakdown by website
        Map<String, BigDecimal> costByWebsite = new LinkedHashMap<>();
        if (!websites.isEmpty()) {
            BigDecimal perSiteCost = directCost.divide(BigDecimal.valueOf(websites.size()), 2, RoundingMode.HALF_UP);
            for (Website w : websites) {
                costByWebsite.put(w.getDomain(), perSiteCost);
            }
        } else {
            costByWebsite.put("unallocated", directCost);
        }

        // Breakdown by region
        Map<String, BigDecimal> costByRegion = new LinkedHashMap<>();
        costByRegion.put("us-east-1", directCost.multiply(new BigDecimal("0.70")).setScale(2, RoundingMode.HALF_UP));
        costByRegion.put("eu-central-1", directCost.multiply(new BigDecimal("0.30")).setScale(2, RoundingMode.HALF_UP));

        // Category breakdown
        Map<String, BigDecimal> costByCategory = new LinkedHashMap<>(tenantCost.costByCategory());
        costByCategory.put("SHARED_OVERHEAD", sharedAllocation);

        String period = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));

        return TenantCostAllocationResponse.builder()
            .tenantId(tenantId)
            .tenantSlug(tenant.getSlug())
            .allocationMethod(method)
            .billingPeriod(period)
            .directInfrastructureCost(directCost)
            .sharedInfrastructureCost(sharedAllocation)
            .allocatedTotalCost(allocatedTotalCost)
            .estimatedCustomerCharge(customerCharge)
            .estimatedGrossMargin(grossMargin)
            .estimatedGrossMarginPercent(grossMarginPercent)
            .currency("USD")
            .costByWebsite(costByWebsite)
            .costByRegion(costByRegion)
            .costByCategory(costByCategory)
            .lineItems(tenantCost.items())
            .build();
    }
}
