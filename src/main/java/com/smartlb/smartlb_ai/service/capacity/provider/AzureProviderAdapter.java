package com.smartlb.smartlb_ai.service.capacity.provider;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cloud provider adapter for Microsoft Azure.
 * Evaluates standard Azure Virtual Machines (D-series), Managed Disks, Bandwidth, and Application Gateway.
 */
@Component
public class AzureProviderAdapter implements CloudProviderAdapter {

    @Override
    public CloudProvider getProvider() {
        return CloudProvider.AZURE;
    }

    private BigDecimal getRegionalMultiplier(String region) {
        if (region == null) return BigDecimal.ONE;
        String r = region.toLowerCase();
        if (r.contains("westeurope") || r.contains("germanywestcentral") || r.contains("eu-central")) {
            return new BigDecimal("1.10");
        }
        if (r.contains("centralindia") || r.contains("ap-south")) {
            return new BigDecimal("1.08");
        }
        return BigDecimal.ONE;
    }

    @Override
    public BigDecimal getComputeHourlyRate(String region, String tierOrSize) {
        // Azure Standard_D2s_v5 (2 vCPU, 8GB RAM): $0.0480/hr
        BigDecimal base = new BigDecimal("0.0480");
        if (tierOrSize != null) {
            String s = tierOrSize.toLowerCase();
            if (s.contains("small") || s.contains("b1s") || s.contains("b2s")) {
                base = new BigDecimal("0.0240");
            } else if (s.contains("d4s") || s.contains("large")) {
                base = new BigDecimal("0.0960");
            }
        }
        return base.multiply(getRegionalMultiplier(region)).setScale(4, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getStorageMonthlyRatePerGb(String region) {
        // Azure Standard SSD: $0.0750 per GB-month
        return new BigDecimal("0.0750").multiply(getRegionalMultiplier(region)).setScale(4, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getEgressRatePerGb(String region) {
        // Azure Internet Egress: $0.0870 per GB
        return new BigDecimal("0.0870");
    }

    @Override
    public BigDecimal getLoadBalancerBaseHourlyRate(String region) {
        // Azure Application Gateway v2: $0.0250 per hour
        return new BigDecimal("0.0250").multiply(getRegionalMultiplier(region)).setScale(4, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getLoadBalancerLcuHourlyRate(String region) {
        // Capacity unit per hour
        return new BigDecimal("0.0080");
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

