package com.smartlb.smartlb_ai.service.billing;

import com.smartlb.smartlb_ai.dto.billing.UsageSummaryResponse;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.UsageAggregate;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.UsageAggregateRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class UsageMeteringService {

    private final UsageAggregateRepository usageRepository;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendRepository;

    @Transactional
    public void recordUsage(
        Long tenantId,
        long requests,
        long successfulRequests,
        long failedRequests,
        long bytesTransferred
    ) {
        if (tenantId == null || requests <= 0) {
            return;
        }

        try {
            Instant now = Instant.now();
            UsageAggregate aggregate = getOrCreateActivePeriodAggregate(tenantId, now);
            usageRepository.incrementUsage(
                aggregate.getId(),
                requests,
                successfulRequests,
                failedRequests,
                Math.max(0, bytesTransferred),
                now
            );
        } catch (Exception e) {
            log.error("Failed to record usage for tenant {}: {}", tenantId, e.getMessage());
        }
    }

    @Transactional
    public void recordAiPrediction(Long tenantId) {
        if (tenantId == null) return;
        try {
            Instant now = Instant.now();
            UsageAggregate aggregate = getOrCreateActivePeriodAggregate(tenantId, now);
            usageRepository.incrementAiPredictions(aggregate.getId(), 1L, now);
        } catch (Exception e) {
            log.warn("Failed to record AI prediction usage for tenant {}: {}", tenantId, e.getMessage());
        }
    }

    @Transactional
    public void recordAnomalyDetection(Long tenantId) {
        if (tenantId == null) return;
        try {
            Instant now = Instant.now();
            UsageAggregate aggregate = getOrCreateActivePeriodAggregate(tenantId, now);
            usageRepository.incrementAnomalyDetections(aggregate.getId(), 1L, now);
        } catch (Exception e) {
            log.warn("Failed to record anomaly detection usage for tenant {}: {}", tenantId, e.getMessage());
        }
    }

    @Transactional
    public void recordReportGeneration(Long tenantId) {
        if (tenantId == null) return;
        try {
            Instant now = Instant.now();
            UsageAggregate aggregate = getOrCreateActivePeriodAggregate(tenantId, now);
            usageRepository.incrementReportGenerations(aggregate.getId(), 1L, now);
        } catch (Exception e) {
            log.warn("Failed to record report generation usage for tenant {}: {}", tenantId, e.getMessage());
        }
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public UsageAggregate getOrCreateActivePeriodAggregate(Long tenantId, Instant referenceTime) {
        return usageRepository.findCurrentByTenantIdAndTimestamp(tenantId, referenceTime)
            .orElseGet(() -> {
                Instant startOfMonth = referenceTime.truncatedTo(ChronoUnit.DAYS).minus(referenceTime.atZone(java.time.ZoneOffset.UTC).getDayOfMonth() - 1, ChronoUnit.DAYS);
                Instant endOfMonth = startOfMonth.plus(30, ChronoUnit.DAYS);

                int websites = (int) websiteRepository.countByTenantId(tenantId);
                int backends = (int) backendRepository.countByTenantId(tenantId);

                UsageAggregate newAggregate = UsageAggregate.builder()
                    .tenantId(tenantId)
                    .billingPeriodStart(startOfMonth)
                    .billingPeriodEnd(endOfMonth)
                    .totalRequests(0L)
                    .successfulRequests(0L)
                    .failedRequests(0L)
                    .totalBytesTransferred(0L)
                    .aiPredictionRequests(0L)
                    .anomalyDetections(0L)
                    .reportGenerations(0L)
                    .peakWebsites(websites)
                    .peakBackends(backends)
                    .lastUpdated(referenceTime)
                    .build();

                try {
                    return usageRepository.saveAndFlush(newAggregate);
                } catch (Exception e) {
                    return usageRepository.findCurrentByTenantIdAndTimestamp(tenantId, referenceTime)
                        .orElse(newAggregate);
                }
            });
    }

    @Transactional(readOnly = true)
    public UsageSummaryResponse getCurrentUsage(Long tenantId) {
        Instant now = Instant.now();
        UsageAggregate aggregate = usageRepository.findCurrentByTenantIdAndTimestamp(tenantId, now)
            .orElse(null);

        int currentWebsites = (int) websiteRepository.countByTenantId(tenantId);
        int currentBackends = (int) backendRepository.countByTenantId(tenantId);

        if (aggregate == null) {
            Instant startOfMonth = now.truncatedTo(ChronoUnit.DAYS).minus(now.atZone(java.time.ZoneOffset.UTC).getDayOfMonth() - 1, ChronoUnit.DAYS);
            return new UsageSummaryResponse(
                tenantId,
                startOfMonth,
                startOfMonth.plus(30, ChronoUnit.DAYS),
                0L, 0L, 0L, 0L, 0L, 0L, 0L,
                currentWebsites,
                currentBackends,
                currentWebsites,
                currentBackends,
                now
            );
        }

        return new UsageSummaryResponse(
            tenantId,
            aggregate.getBillingPeriodStart(),
            aggregate.getBillingPeriodEnd(),
            aggregate.getTotalRequests(),
            aggregate.getSuccessfulRequests(),
            aggregate.getFailedRequests(),
            aggregate.getTotalBytesTransferred(),
            aggregate.getAiPredictionRequests(),
            aggregate.getAnomalyDetections(),
            aggregate.getReportGenerations(),
            currentWebsites,
            currentBackends,
            Math.max(aggregate.getPeakWebsites(), currentWebsites),
            Math.max(aggregate.getPeakBackends(), currentBackends),
            aggregate.getLastUpdated()
        );
    }
}
