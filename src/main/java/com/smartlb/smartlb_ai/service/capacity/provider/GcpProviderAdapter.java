package com.smartlb.smartlb_ai.service.capacity.provider;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cloud provider adapter for Google Cloud Platform (GCP).
 * Evaluates standard Compute Engine (e2-series), Persistent Disk, Network Egress, and Cloud Load Balancing.
 */
@Component
public class GcpProviderAdapter implements CloudProviderAdapter {

    @Override
    public CloudProvider getProvider() {
        return CloudProvider.GCP;
    }

    private BigDecimal getRegionalMultiplier(String region) {
        if (region == null) return BigDecimal.ONE;
        String r = region.toLowerCase();
        if (r.contains("europe-west") || r.contains("eu-central")) {
            return new BigDecimal("1.10");
        }
        if (r.contains("asia-south") || r.contains("ap-south")) {
            return new BigDecimal("1.05");
        }
        return BigDecimal.ONE;
    }

    @Override
    public BigDecimal getComputeHourlyRate(String region, String tierOrSize) {
        // GCP e2-medium (2 vCPU, 4GB RAM): $0.0385/hr
        BigDecimal base = new BigDecimal("0.0385");
        if (tierOrSize != null) {
            String s = tierOrSize.toLowerCase();
            if (s.contains("micro") || s.contains("small")) {
                base = new BigDecimal("0.0192");
            } else if (s.contains("standard-4") || s.contains("large")) {
                base = new BigDecimal("0.0770");
            }
        }
        return base.multiply(getRegionalMultiplier(region)).setScale(4, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getStorageMonthlyRatePerGb(String region) {
        // Standard Persistent Disk: $0.0400 per GB-month
        return new BigDecimal("0.0400").multiply(getRegionalMultiplier(region)).setScale(4, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getEgressRatePerGb(String region) {
        // Google Worldwide Network Egress: $0.0850 per GB
        return new BigDecimal("0.0850");
    }

    @Override
    public BigDecimal getLoadBalancerBaseHourlyRate(String region) {
        // Cloud Load Balancing: $0.0250 per hour
        return new BigDecimal("0.0250").multiply(getRegionalMultiplier(region)).setScale(4, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getLoadBalancerLcuHourlyRate(String region) {
        // Forwarding rule processed data unit per hour
        return new BigDecimal("0.0075");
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

