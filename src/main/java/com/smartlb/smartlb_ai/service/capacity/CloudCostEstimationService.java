package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.cost.CostBreakdownItem;
import com.smartlb.smartlb_ai.dto.cost.CostEstimateResponse;
import com.smartlb.smartlb_ai.entity.CloudPricingRate;
import com.smartlb.smartlb_ai.entity.InfrastructureResource;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.InfrastructureResourceType;
import com.smartlb.smartlb_ai.repository.CloudPricingRateRepository;
import com.smartlb.smartlb_ai.repository.InfrastructureResourceRepository;
import com.smartlb.smartlb_ai.service.capacity.provider.CloudProviderAdapter;
import com.smartlb.smartlb_ai.service.capacity.provider.CloudProviderFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Provider-agnostic cloud cost estimation service.
 * Models hourly, daily, and monthly infrastructure expenses with decimal-safe precision.
 * Clearly separates estimated cost models from actual cloud provider invoices.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CloudCostEstimationService {

    private final InfrastructureResourceRepository resourceRepository;
    private final CloudPricingRateRepository pricingRateRepository;
    private final CloudProviderFactory providerFactory;

    public static final BigDecimal MONTHLY_HOURS = new BigDecimal("730.00");
    public static final BigDecimal DAILY_HOURS = new BigDecimal("24.00");

    /**
     * Estimates multi-cloud infrastructure cost for an entire tenant or platform fleet.
     */
    @Transactional(readOnly = true)
    public CostEstimateResponse estimateCost(Long tenantId, CloudProvider targetProvider, String targetRegion) {
        CloudProvider provider = targetProvider != null ? targetProvider : CloudProvider.SELF_HOSTED;
        String region = targetRegion != null ? targetRegion : "us-east-1";
        CloudProviderAdapter adapter = providerFactory.getAdapter(provider);

        List<InfrastructureResource> resources = tenantId != null
            ? resourceRepository.findByTenantId(tenantId)
            : resourceRepository.findAll();

        BigDecimal computeSubtotal = BigDecimal.ZERO;
        BigDecimal storageSubtotal = BigDecimal.ZERO;
        BigDecimal egressSubtotal = BigDecimal.ZERO;
        BigDecimal lbSubtotal = BigDecimal.ZERO;

        List<CostBreakdownItem> lineItems = new ArrayList<>();

        long activeComputeCount = 0;
        long totalStorageGb = 0;
        long estimatedEgressGbPerMonth = 500; // Standard monthly baseline per tenant

        for (InfrastructureResource res : resources) {
            String resRegion = res.getRegion() != null ? res.getRegion() : region;

            if (res.getResourceType() == InfrastructureResourceType.CONTAINER || res.getResourceType() == InfrastructureResourceType.COMPUTE_INSTANCE) {
                activeComputeCount++;
                BigDecimal hourlyRate = getCustomOrAdapterComputeRate(provider, resRegion, "standard", adapter);
                BigDecimal monthlyItem = hourlyRate.multiply(MONTHLY_HOURS).setScale(2, RoundingMode.HALF_UP);
                computeSubtotal = computeSubtotal.add(monthlyItem);

                lineItems.add(CostBreakdownItem.builder()
                    .category("COMPUTE")
                    .resourceName(res.getName())
                    .region(resRegion)
                    .quantity(1.0)
                    .unit("instance-month")
                    .unitRate(hourlyRate)
                    .monthlySubtotal(monthlyItem)
                    .currency(adapter.getCurrency())
                    .build());
            }

            long storage = res.getAllocatedStorageGb() != null ? res.getAllocatedStorageGb() : 20L;
            totalStorageGb += storage;
        }

        // Storage line item
        BigDecimal storageRatePerGbMonth = adapter.getStorageMonthlyRatePerGb(region);
        storageSubtotal = storageRatePerGbMonth.multiply(BigDecimal.valueOf(Math.max(20L, totalStorageGb)))
            .setScale(2, RoundingMode.HALF_UP);

        lineItems.add(CostBreakdownItem.builder()
            .category("STORAGE")
            .resourceName("Persistent Disks & Logs")
            .region(region)
            .quantity((double) Math.max(20L, totalStorageGb))
            .unit("GB-month")
            .unitRate(storageRatePerGbMonth)
            .monthlySubtotal(storageSubtotal)
            .currency(adapter.getCurrency())
            .build());

        // Network Egress line item
        BigDecimal egressRate = adapter.getEgressRatePerGb(region);
        egressSubtotal = egressRate.multiply(BigDecimal.valueOf(estimatedEgressGbPerMonth))
            .setScale(2, RoundingMode.HALF_UP);

        lineItems.add(CostBreakdownItem.builder()
            .category("NETWORK_EGRESS")
            .resourceName("Internet Data Transfer Out")
            .region(region)
            .quantity((double) estimatedEgressGbPerMonth)
            .unit("GB")
            .unitRate(egressRate)
            .monthlySubtotal(egressSubtotal)
            .currency(adapter.getCurrency())
            .build());

        // Load Balancer Service line item
        BigDecimal lbBaseHourly = adapter.getLoadBalancerBaseHourlyRate(region);
        BigDecimal lbMonthly = lbBaseHourly.multiply(MONTHLY_HOURS).setScale(2, RoundingMode.HALF_UP);
        lbSubtotal = lbMonthly;

        lineItems.add(CostBreakdownItem.builder()
            .category("LOAD_BALANCING")
            .resourceName("SmartLB-AI Routing Plane")
            .region(region)
            .quantity(1.0)
            .unit("service-month")
            .unitRate(lbBaseHourly)
            .monthlySubtotal(lbSubtotal)
            .currency(adapter.getCurrency())
            .build());

        BigDecimal totalMonthlyCost = computeSubtotal
            .add(storageSubtotal)
            .add(egressSubtotal)
            .add(lbSubtotal)
            .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalDailyCost = totalMonthlyCost.divide(new BigDecimal("30.42"), 2, RoundingMode.HALF_UP);
        BigDecimal totalHourlyCost = totalMonthlyCost.divide(MONTHLY_HOURS, 4, RoundingMode.HALF_UP);

        // Approximate cost per million requests based on 1M requests consuming ~100GB egress + compute
        BigDecimal costPerMillion = totalMonthlyCost.divide(new BigDecimal("5.0"), 2, RoundingMode.HALF_UP);

        Map<String, BigDecimal> byCategory = new LinkedHashMap<>();
        byCategory.put("COMPUTE", computeSubtotal);
        byCategory.put("STORAGE", storageSubtotal);
        byCategory.put("NETWORK_EGRESS", egressSubtotal);
        byCategory.put("LOAD_BALANCING", lbSubtotal);

        return CostEstimateResponse.builder()
            .provider(provider)
            .region(region)
            .estimatedHourlyCost(totalHourlyCost)
            .estimatedDailyCost(totalDailyCost)
            .estimatedMonthlyCost(totalMonthlyCost)
            .estimatedCostPerMillionRequests(costPerMillion)
            .currency(adapter.getCurrency())
            .costByCategory(byCategory)
            .items(lineItems)
            .usesLivePricing(adapter.isLiveApiAvailable())
            .pricingNote("Estimates are architectural projections based on standard " + provider.name()
                + " pricing models. Never presented as real cloud invoices.")
            .build();
    }

    private BigDecimal getCustomOrAdapterComputeRate(CloudProvider provider, String region, String tier, CloudProviderAdapter adapter) {
        Optional<CloudPricingRate> customRate = pricingRateRepository
            .findByProviderAndRegionAndResourceTypeAndTierOrSize(
                provider, region, InfrastructureResourceType.COMPUTE_INSTANCE, tier
            );
        return customRate.map(CloudPricingRate::getUnitPriceHourly)
            .orElseGet(() -> adapter.getComputeHourlyRate(region, tier));
    }
}

