package com.smartlb.smartlb_ai.service.capacity.provider;

import com.smartlb.smartlb_ai.enums.CloudProvider;

import java.math.BigDecimal;

/**
 * Standard provider abstraction interface for cloud and on-premise infrastructure cost models.
 */
public interface CloudProviderAdapter {

    CloudProvider getProvider();

    BigDecimal getComputeHourlyRate(String region, String tierOrSize);

    BigDecimal getStorageMonthlyRatePerGb(String region);

    BigDecimal getEgressRatePerGb(String region);

    BigDecimal getLoadBalancerBaseHourlyRate(String region);

    BigDecimal getLoadBalancerLcuHourlyRate(String region);

    boolean isLiveApiAvailable();

    String getCurrency();
}

