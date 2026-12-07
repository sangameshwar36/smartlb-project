package com.smartlb.smartlb_ai.service.capacity.provider;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cloud provider adapter for Amazon Web Services (AWS).
 * Evaluates standard EC2, EBS gp3, Internet Egress, and ALB pricing.
 */
@Component
public class AwsProviderAdapter implements CloudProviderAdapter {

    @Override
    public CloudProvider getProvider() {
        return CloudProvider.AWS;
    }

    private BigDecimal getRegionalMultiplier(String region) {
        if (region == null) return BigDecimal.ONE;
        String r = region.toLowerCase();
        if (r.contains("eu-central") || r.contains("eu-west")) {
            return new BigDecimal("1.12"); // European regions typically ~12% higher than us-east-1
        }
        if (r.contains("ap-south") || r.contains("ap-southeast")) {
            return new BigDecimal("1.06");
        }
        if (r.contains("sa-east")) {
            return new BigDecimal("1.35");
        }
        return BigDecimal.ONE; // us-east-1 baseline
    }

    @Override
    public BigDecimal getComputeHourlyRate(String region, String tierOrSize) {
        // AWS t3.medium baseline (2 vCPU, 4GB RAM) = $0.0416/hr
        BigDecimal base = new BigDecimal("0.0416");
        if (tierOrSize != null) {
            String s = tierOrSize.toLowerCase();
            if (s.contains("small") || s.contains("nano") || s.contains("micro")) {
                base = new BigDecimal("0.0208");
            } else if (s.contains("large") && !s.contains("xlarge")) {
                base = new BigDecimal("0.0832");
            } else if (s.contains("xlarge")) {
                base = new BigDecimal("0.1664");
            }
        }
        return base.multiply(getRegionalMultiplier(region)).setScale(4, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getStorageMonthlyRatePerGb(String region) {
        // EBS gp3 volume: $0.0800 per GB-month
        return new BigDecimal("0.0800").multiply(getRegionalMultiplier(region)).setScale(4, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getEgressRatePerGb(String region) {
        // AWS Internet Data Transfer Out: $0.0900 per GB
        return new BigDecimal("0.0900");
    }

    @Override
    public BigDecimal getLoadBalancerBaseHourlyRate(String region) {
        // AWS Application Load Balancer: $0.0225 per hour
        return new BigDecimal("0.0225").multiply(getRegionalMultiplier(region)).setScale(4, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getLoadBalancerLcuHourlyRate(String region) {
        // AWS ALB LCU: $0.0080 per LCU-hour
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

