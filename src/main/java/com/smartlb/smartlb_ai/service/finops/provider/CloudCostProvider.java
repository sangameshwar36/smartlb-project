package com.smartlb.smartlb_ai.service.finops.provider;

import com.smartlb.smartlb_ai.dto.finops.CloudServiceCost;

import java.math.BigDecimal;
import java.util.List;

/**
 * Provider interface for cloud cost telemetry ingestion.
 */
public interface CloudCostProvider {

    /**
     * Provider identification (e.g. AWS_COST_EXPLORER, SIMULATED).
     */
    String getProviderName();

    /**
     * Retrieve cost breakdown by cloud service (Compute/EKS, Aurora RDS, ElastiCache, ALB/Egress).
     */
    List<CloudServiceCost> getCostBreakdown(String period);

    /**
     * Total cloud spend in the requested period.
     */
    BigDecimal getTotalCost(String period);

    /**
     * Forecasted cloud spend at period/month end.
     */
    BigDecimal getForecastedCost(String period);
}
