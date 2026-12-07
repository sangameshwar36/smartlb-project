package com.smartlb.smartlb_ai.service.capacity.provider;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Baseline provider adapter representing on-premise, colocation, or bare-metal infrastructure.
 */
@Component
public class SelfHostedProviderAdapter implements CloudProviderAdapter {

    @Override
    public CloudProvider getProvider() {
        return CloudProvider.SELF_HOSTED;
    }

    @Override
    public BigDecimal getComputeHourlyRate(String region, String tierOrSize) {
        // Amortized hardware and power cost estimate: ~$0.0200/hr
        return new BigDecimal("0.0200");
    }

    @Override
    public BigDecimal getStorageMonthlyRatePerGb(String region) {
        return new BigDecimal("0.0200");
    }

    @Override
    public BigDecimal getEgressRatePerGb(String region) {
        // Bandwidth flat rate estimate
        return new BigDecimal("0.0050");
    }

    @Override
    public BigDecimal getLoadBalancerBaseHourlyRate(String region) {
        return new BigDecimal("0.0050");
    }

    @Override
    public BigDecimal getLoadBalancerLcuHourlyRate(String region) {
        return new BigDecimal("0.0020");
    }

    @Override
    public boolean isLiveApiAvailable() {
        return false;
    }

    @Override
    public String getCurrency() {
        return "USD";
    }
}

