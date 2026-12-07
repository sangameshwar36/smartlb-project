package com.smartlb.smartlb_ai.service.finops.provider;

import com.smartlb.smartlb_ai.dto.finops.CloudServiceCost;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.InfrastructureResourceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic realistic cost telemetry provider for test, local, and dev profiles
 * without requiring external AWS credentials or Cost Explorer network access.
 */
@Component("simulatedCloudCostAdapter")
@Primary
@RequiredArgsConstructor
@Slf4j
public class SimulatedCloudCostAdapter implements CloudCostProvider {

    private final InfrastructureResourceRepository resourceRepository;
    private final BackendServerRepository backendRepository;

    @Override
    public String getProviderName() {
        return "SIMULATED_FINOPS_TELEMETRY";
    }

    @Override
    public List<CloudServiceCost> getCostBreakdown(String period) {
        long resourceCount = Math.max(3L, resourceRepository.count());
        long backendCount = Math.max(2L, backendRepository.count());

        // Dynamic, realistic sizing based on active fleet inventory
        BigDecimal computeCost = BigDecimal.valueOf(resourceCount).multiply(new BigDecimal("38.50"))
            .add(BigDecimal.valueOf(backendCount).multiply(new BigDecimal("12.00")))
            .setScale(2, RoundingMode.HALF_UP);

        BigDecimal auroraCost = new BigDecimal("68.00");
        BigDecimal redisCost = new BigDecimal("34.50");
        BigDecimal albCost = new BigDecimal("22.50").add(BigDecimal.valueOf(backendCount).multiply(new BigDecimal("2.50")))
            .setScale(2, RoundingMode.HALF_UP);
        BigDecimal s3LogsCost = new BigDecimal("9.50");

        BigDecimal total = computeCost.add(auroraCost).add(redisCost).add(albCost).add(s3LogsCost);

        List<CloudServiceCost> list = new ArrayList<>();
        list.add(new CloudServiceCost("AWS EKS & EC2 Compute", computeCost, "USD", calculatePct(computeCost, total)));
        list.add(new CloudServiceCost("Amazon Aurora PostgreSQL", auroraCost, "USD", calculatePct(auroraCost, total)));
        list.add(new CloudServiceCost("Amazon ElastiCache Redis", redisCost, "USD", calculatePct(redisCost, total)));
        list.add(new CloudServiceCost("Application Load Balancer & Egress", albCost, "USD", calculatePct(albCost, total)));
        list.add(new CloudServiceCost("Amazon S3 & CloudWatch Logs", s3LogsCost, "USD", calculatePct(s3LogsCost, total)));

        return list;
    }

    @Override
    public BigDecimal getTotalCost(String period) {
        return getCostBreakdown(period).stream()
            .map(CloudServiceCost::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getForecastedCost(String period) {
        return getTotalCost(period).multiply(new BigDecimal("1.10")).setScale(2, RoundingMode.HALF_UP);
    }

    private double calculatePct(BigDecimal part, BigDecimal total) {
        if (total.compareTo(BigDecimal.ZERO) == 0) return 0.0;
        return part.divide(total, 4, RoundingMode.HALF_UP).doubleValue() * 100.0;
    }
}
