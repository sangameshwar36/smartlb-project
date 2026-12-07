package com.smartlb.smartlb_ai.dto.cost;

import com.smartlb.smartlb_ai.enums.CostAllocationMethod;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Builder
public record TenantCostAllocationResponse(
    Long tenantId,
    String tenantSlug,
    CostAllocationMethod allocationMethod,
    String billingPeriod,
    BigDecimal directInfrastructureCost,
    BigDecimal sharedInfrastructureCost,
    BigDecimal allocatedTotalCost,
    BigDecimal estimatedCustomerCharge,
    BigDecimal estimatedGrossMargin,
    Double estimatedGrossMarginPercent,
    String currency,
    Map<String, BigDecimal> costByWebsite,
    Map<String, BigDecimal> costByRegion,
    Map<String, BigDecimal> costByCategory,
    List<CostBreakdownItem> lineItems
) {}

